import { test, expect, type APIRequestContext } from '@playwright/test';
import { randomUUID } from 'node:crypto';

async function post(api: APIRequestContext, path: string, data: unknown) {
    const csrf = await (await api.get('/api/csrf')).json();
    const response = await api.post(path, { data, headers: { [csrf.headerName]: csrf.token } });
    expect(response.ok(), `${path}: ${await response.text()}`).toBe(true);
    return response.json();
}

test('passenger request, confirmation, completed trip and review', async ({ browser, baseURL }) => {
    const driver = await browser.newContext({ baseURL });
    const passenger = await browser.newContext({ baseURL, viewport: { width: 390, height: 844 } });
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
            name: 'Водитель',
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
        await post(passenger.request, '/api/auth/register', {
            ...credentials,
            name: 'Пассажир',
            email: `passenger-${suffix}@example.test`,
            vehicle: null,
        });
        const day = new Date(Date.now() + 3 * 86400000).toISOString().slice(0, 10);
        const trip = await post(driver.request, '/api/trips', {
            from: {
                label: 'Бишкек',
                localityKey: 'bishkek',
                localityName: 'Бишкек',
                latitude: 42.87,
                longitude: 74.6,
            },
            to: {
                label: 'Нарын',
                localityKey: 'naryn',
                localityName: 'Нарын',
                latitude: 41.43,
                longitude: 75.99,
            },
            departureAt: `${day}T10:00:00+06:00`,
            offeredSeats: 2,
            pricePerPassenger: '500',
            allowsParcels: false,
            allowsBaggage: true,
            comment: null,
        });
        for (const context of [driver, passenger])
            await context.route('**/api/maps/route?**', (route) =>
                route.fulfill({ status: 503, json: { code: 'map_unavailable' } }),
            );
        const url = `/details.html?type=trip&id=${trip.id}`;
        const passengerPage = await passenger.newPage();
        await passengerPage.goto(url);
        await passengerPage.getByRole('button', { name: 'Отправить заявку на место', exact: true }).click();
        await expect(passengerPage.locator('.details-item .sg-status--waiting')).toBeVisible();
        const driverPage = await driver.newPage();
        await driverPage.goto(url);
        await driverPage.getByRole('button', { name: 'Подтвердить', exact: true }).click();
        await expect(driverPage.locator('.details-item .sg-status--success')).toBeVisible();
        await driverPage.getByRole('button', { name: 'Завершить поездку', exact: true }).click();
        await driverPage.locator('dialog .sg-btn--primary').click();
        await expect(driverPage.locator('.details-item .sg-status--neutral')).toBeVisible();
        await passengerPage.reload();
        await passengerPage.getByRole('button', { name: 'Оставить отзыв', exact: true }).click();
        const form = passengerPage.locator('.review-form');
        await form.locator('select').selectOption('5');
        await form.locator('textarea').fill('Всё прошло хорошо');
        await form.locator('button').click();
        await expect(passengerPage.locator('.review-own')).toContainText('5');
        await passengerPage.reload();
        await expect(passengerPage.locator('.review-own')).toContainText('5');
        const result = await (await driver.request.get(`/api/trips/${trip.id}`)).json();
        expect(result.status).toBe('COMPLETED');
    } finally {
        await driver.close();
        await passenger.close();
    }
});
