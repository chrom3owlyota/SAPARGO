import { test, expect, type APIRequestContext } from '@playwright/test';
import { randomUUID } from 'node:crypto';

async function post(api: APIRequestContext, path: string, data: unknown) {
    const token = await (await api.get('/api/csrf')).json();
    const response = await api.post(path, { data, headers: { [token.headerName]: token.token } });
    expect(response.ok(), `${path}: ${await response.text()}`).toBe(true);
    return response.json();
}
const endpoints = { cargo: 'cargo-requests', parcel: 'parcel-orders', ride: 'ride-requests' };
const completedLabels = {
    cargo: 'Завершить перевозку',
    parcel: 'Завершить доставку',
    ride: 'Завершить поездку',
};
for (const type of Object.keys(endpoints) as (keyof typeof endpoints)[]) {
    test(`${type}: offer, selection, contacts and completion`, async ({ browser, baseURL }) => {
        const customer = await browser.newContext({ baseURL, viewport: { width: 390, height: 844 } });
        const driver = await browser.newContext({ baseURL, viewport: { width: 1280, height: 900 } });
        try {
            const suffix = randomUUID();
            const credentials = {
                password: 'Test-password-123',
                passwordConfirmation: 'Test-password-123',
                language: 'ru',
                phone: '+996555123456',
            };
            await post(customer.request, '/api/auth/register', {
                ...credentials,
                name: 'Клиент',
                email: `client-${suffix}@example.test`,
                vehicle: null,
            });
            const account = await post(driver.request, '/api/auth/register', {
                ...credentials,
                name: 'Водитель',
                email: `driver-${suffix}@example.test`,
                vehicle: {
                    type: type === 'cargo' ? 'PORTER' : 'CAR',
                    brand: 'Hyundai',
                    model: type === 'cargo' ? 'Porter' : 'Sonata',
                    licensePlate: suffix.slice(0, 8),
                    color: 'Белый',
                    passengerCapacity: 4,
                    loadCapacityKg: type === 'cargo' ? '1000' : null,
                    bodyType: type === 'cargo' ? 'OPEN' : null,
                },
            });
            await driver.addInitScript(
                (id) => localStorage.setItem(`sapargo.role.${id}`, 'driver'),
                account.id,
            );
            const day = new Date(Date.now() + 3 * 86400000).toISOString().slice(0, 10);
            const from = {
                label: 'Бишкек',
                localityKey: 'bishkek',
                localityName: 'Бишкек',
                latitude: 42.87,
                longitude: 74.6,
            };
            const to = {
                label: 'Нарын',
                localityKey: 'naryn',
                localityName: 'Нарын',
                latitude: 41.43,
                longitude: 75.99,
            };
            const body =
                type === 'cargo'
                    ? {
                          from,
                          to,
                          departureAt: `${day}T10:00:00+06:00`,
                          cargoType: 'Мебель',
                          vehicleType: 'PORTER',
                          weightKg: '20',
                          dimensions: '40 × 30 × 20',
                          budget: '2000',
                          comment: null,
                          loaders: 0,
                      }
                    : type === 'parcel'
                      ? {
                            from,
                            to,
                            category: 'BOX',
                            description: 'Коробка',
                            weightKg: '2',
                            dimensions: '20 × 20',
                            budget: '1000',
                            date: day,
                        }
                      : {
                            from,
                            to,
                            departureAt: `${day}T10:00:00+06:00`,
                            passengers: 1,
                            baggage: false,
                            desiredPrice: '500',
                            comment: null,
                            contactMethod: 'CALL',
                        };
            const publication = await post(customer.request, `/api/${endpoints[type]}`, body);
            const url = `/details.html?type=${type}&id=${publication.id}`;
            for (const context of [customer, driver])
                await context.route('**/api/maps/route?**', (route) =>
                    route.fulfill({ status: 503, json: { code: 'map_unavailable' } }),
                );
            const driverPage = await driver.newPage();
            await driverPage.goto(url);
            const form = driverPage.locator('.details-inline-form');
            await form.locator('input[type=number]').fill('450');
            if (type === 'parcel') {
                await form.locator('.sg-date input[type=text]').fill(day);
                await form.locator('.sg-date input[type=time]').fill('09:00');
            }
            await form.locator('.sg-btn--primary').click();
            await expect(driverPage.locator('.details-offer')).toHaveCount(1);
            const customerPage = await customer.newPage();
            await customerPage.goto(url);
            await customerPage.locator('.details-offer .sg-btn--primary').click();
            await expect(customerPage.locator('dialog')).toContainText('450');
            await customerPage.locator('dialog .sg-btn--primary').click();
            await expect(customerPage.locator('.details-offer .sg-status--success')).toBeVisible();
            await driverPage.reload();
            await driverPage.getByRole('button', { name: 'Показать контакты', exact: true }).click();
            await expect(driverPage.locator('a[href="tel:+996555123456"]')).toBeVisible();
            await driverPage.getByRole('button', { name: completedLabels[type], exact: true }).click();
            await driverPage.locator('dialog .sg-btn--primary').click();
            await expect(
                driverPage.getByRole('button', { name: completedLabels[type], exact: true }),
            ).toHaveCount(0);
            const result = await (
                await customer.request.get(`/api/${endpoints[type]}/${publication.id}`)
            ).json();
            expect(result.status).toBe('COMPLETED');
        } finally {
            await customer.close();
            await driver.close();
        }
    });
}
