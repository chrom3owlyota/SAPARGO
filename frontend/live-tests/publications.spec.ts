import { test, expect } from '@playwright/test';
import { randomUUID } from 'node:crypto';

const endpoints = {
    trip: 'trips',
    cargo: 'cargo-requests',
    parcel: 'parcel-orders',
    ride: 'ride-requests',
    'free-transport': 'free-transports',
};
for (const type of Object.keys(endpoints) as (keyof typeof endpoints)[]) {
    test(`create ${type} through the form and load the saved publication`, async ({ page }) => {
        const driver = type === 'trip' || type === 'free-transport';
        const suffix = randomUUID();
        const csrf = await (await page.request.get('/api/csrf')).json();
        const response = await page.request.post('/api/auth/register', {
            headers: { [csrf.headerName]: csrf.token },
            data: {
                name: 'Проверка формы',
                email: `${suffix}@example.test`,
                password: 'Test-password-123',
                passwordConfirmation: 'Test-password-123',
                language: 'ru',
                phone: '+996555123456',
                vehicle: driver
                    ? {
                          type: 'CAR',
                          brand: 'Toyota',
                          model: 'Camry',
                          licensePlate: suffix.slice(0, 8),
                          color: 'Белый',
                          passengerCapacity: 4,
                          loadCapacityKg: null,
                          bodyType: null,
                      }
                    : null,
            },
        });
        expect(response.status(), await response.text()).toBe(201);
        const account = await response.json();
        if (driver)
            await page.addInitScript(
                (id) => localStorage.setItem(`sapargo.role.${id}`, 'driver'),
                account.id,
            );
        const from = {
            label: 'Бишкек, Кыргызстан',
            localityKey: 'bishkek',
            localityName: 'Бишкек',
            latitude: 42.87,
            longitude: 74.6,
        };
        const to = {
            label: 'Нарын, Кыргызстан',
            localityKey: 'naryn',
            localityName: 'Нарын',
            latitude: 41.43,
            longitude: 75.99,
        };
        await page.route('**/api/maps/places?**', (route) => route.fulfill({ json: { items: [from, to] } }));
        await page.route('**/api/maps/route?**', (route) =>
            route.fulfill({ status: 503, json: { code: 'map_unavailable' } }),
        );
        await page.goto(`/create.html?type=${type}`);
        await page.locator(`#${type}-from`).fill('Бишкек');
        await page.getByRole('option', { name: from.label }).click();
        await page.locator(`#${type}-to`).fill('Нарын');
        await page.getByRole('option', { name: to.label }).click();
        const day = new Date(Date.now() + 3 * 86400000).toISOString().slice(0, 10);
        if (type === 'free-transport') {
            await page.locator(`#${type}-availableFrom`).fill(day);
            await page.locator(`#${type}-availableFrom-time`).fill('08:00');
            await page.locator(`#${type}-availableUntil`).fill(day);
            await page.locator(`#${type}-availableUntil-time`).fill('20:00');
            await page.locator(`#${type}-price`).fill('1500');
        } else {
            await page.locator(`#${type}-date`).fill(day);
            if (type !== 'parcel') await page.locator(`#${type}-time`).fill('10:00');
            if (type === 'trip') {
                await page.locator('#trip-offeredSeats').fill('2');
                await page.locator('#trip-pricePerPassenger').fill('500');
            } else if (type === 'ride') {
                await page.locator('#ride-passengers').fill('2');
                await page.locator('#ride-contactMethod').selectOption('CALL');
            } else {
                await page.locator(`#${type}-weightKg`).fill('10.5');
                await page.locator(`#${type}-dimensions`).fill('40 × 30 × 20 см');
                await page.locator(`#${type}-budget`).fill('1200');
                if (type === 'cargo') {
                    await page.locator('#cargo-vehicleType').selectOption('PORTER');
                    await page.locator('#cargo-cargoType').fill('Мебель');
                    await page.locator('#cargo-loaders').selectOption('3');
                } else {
                    await page.locator('#parcel-category').selectOption('BOX');
                    await page.locator('#parcel-description').fill('Коробка с вещами');
                }
            }
        }
        const saved = page.waitForResponse(
            (result) =>
                new URL(result.url()).pathname === `/api/${endpoints[type]}` &&
                result.request().method() === 'POST',
        );
        await page.locator(`#${type}-form button[type=submit]`).click();
        const created = await saved;
        expect(created.status(), await created.text()).toBe(201);
        const publication = await created.json();
        await expect(page).toHaveURL(new RegExp(`details.html\\?type=${type}&id=${publication.id}`));
        await expect(page.locator('.details-card')).toBeVisible();
        await page.reload();
        await expect(page.locator('.details-card')).toBeVisible();
        await expect(page.locator('.details-head__route')).toContainText('Бишкек');
        expect(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)).toBe(false);
    });
}
