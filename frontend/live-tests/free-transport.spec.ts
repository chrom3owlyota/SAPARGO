import { test, expect, type APIRequestContext } from '@playwright/test';
import { randomUUID } from 'node:crypto';

async function post(api: APIRequestContext, path: string, data: unknown) {
    const csrf = await (await api.get('/api/csrf')).json();
    const response = await api.post(path, { data, headers: { [csrf.headerName]: csrf.token } });
    expect(response.ok(), `${path}: ${await response.text()}`).toBe(true);
    return response.json();
}

test('client sends a request and driver accepts and completes it with the real API', async ({
    browser,
    baseURL,
}) => {
    const driver = await browser.newContext({ baseURL, viewport: { width: 390, height: 844 } });
    const client = await browser.newContext({ baseURL, viewport: { width: 1280, height: 900 } });
    try {
        const suffix = randomUUID();
        const credentials = {
            password: 'Test-password-123',
            passwordConfirmation: 'Test-password-123',
            language: 'ru',
            phone: '+996555123456',
        };
        await post(driver.request, '/api/auth/register', {
            ...credentials,
            name: 'Тестовый водитель',
            email: `driver-${suffix}@example.test`,
            vehicle: {
                type: 'CAR',
                brand: 'Toyota',
                model: 'Camry',
                licensePlate: suffix.slice(0, 8),
                color: 'Белый',
                passengerCapacity: 4,
                loadCapacityKg: null,
                bodyType: null,
            },
        });
        await post(client.request, '/api/auth/register', {
            ...credentials,
            name: 'Тестовый клиент',
            email: `client-${suffix}@example.test`,
            vehicle: null,
        });
        const day = new Date(Date.now() + 3 * 86400000).toISOString().slice(0, 10);
        const transport = await post(driver.request, '/api/free-transports', {
            mode: 'AREA',
            from: null,
            to: null,
            area: {
                label: 'Бишкек, Кыргызстан',
                localityKey: 'bishkek',
                localityName: 'Бишкек',
                latitude: 42.87,
                longitude: 74.6,
            },
            availableFrom: `${day}T08:00:00+06:00`,
            availableUntil: `${day}T20:00:00+06:00`,
            conditions: 'Проверка React',
            priceUnit: 'PER_TRIP',
            price: '1500',
        });
        const url = `/details.html?type=free-transport&id=${transport.id}`;
        const clientPage = await client.newPage();
        await clientPage.goto(url);
        await clientPage.locator('#free-request-date').fill(day);
        await clientPage.locator('#free-request-description').fill('Коробки для перевозки');
        await clientPage.locator('.free-transport-request-form button[type=submit]').click();
        await expect(clientPage.locator('.free-transport-request')).toHaveCount(1);
        const driverPage = await driver.newPage();
        await driverPage.goto(url);
        const row = driverPage.locator('.free-transport-request');
        await row.getByRole('button', { name: 'Принять', exact: true }).click();
        await driverPage.locator('dialog .sg-btn--primary').click();
        await expect(row.locator('.sg-status--success')).toBeVisible();
        await clientPage.reload();
        await clientPage.getByRole('button', { name: 'Показать контакты', exact: true }).click();
        await expect(clientPage.locator('a[href="tel:+996555123456"]')).toBeVisible();
        await row.locator('.sg-btn--primary').click();
        await driverPage.locator('dialog .sg-btn--primary').click();
        await expect(row.locator('.sg-status--neutral')).toBeVisible();
        const result = await (await driver.request.get(`/api/free-transports/${transport.id}`)).json();
        expect(result.status).toBe('COMPLETED');
        expect(result.active).toBe(false);
        await clientPage.reload();
        await expect(clientPage.locator('.free-transport-request .sg-status--neutral')).toBeVisible();
        await clientPage.getByRole('button', { name: 'Показать контакты', exact: true }).click();
        await expect(clientPage.locator('a[href="tel:+996555123456"]')).toBeVisible();
    } finally {
        await driver.close();
        await client.close();
    }
});
