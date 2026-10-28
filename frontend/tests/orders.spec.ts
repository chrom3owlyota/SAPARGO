import { expect, test } from '@playwright/test';

for (const language of ['ru', 'ky'] as const) {
    test(`accepting and cancelling a request refreshes contacts and statuses (${language})`, async ({
        page,
    }) => {
        const driver = { id: 'driver', name: 'Водитель' };
        const customer = { id: 'customer', name: 'Клиент' };
        const vehicle = {
            id: 'car',
            type: 'CAR',
            brand: 'Toyota',
            model: 'Camry',
            color: 'Белый',
            passengerCapacity: 4,
            loadCapacityKg: null,
            bodyType: null,
        };
        const publication = {
            id: 'transport',
            driver,
            vehicle,
            mode: 'AREA',
            from: null,
            to: null,
            area: { label: 'Бишкек', localityKey: 'bishkek', localityName: 'Бишкек' },
            availableFrom: '2030-01-01T09:00:00+06:00',
            availableUntil: '2030-01-03T20:00:00+06:00',
            conditions: null,
            priceUnit: 'PER_TRIP',
            price: '1500.00',
            status: 'OPEN',
            active: true,
        };
        const rows = [
            {
                id: 'first',
                freeTransportId: publication.id,
                client: customer,
                date: '2030-01-02',
                description: 'Перевезти коробки',
                comment: null,
                status: 'PENDING',
            },
            {
                id: 'second',
                freeTransportId: publication.id,
                client: { id: 'other', name: 'Другой клиент' },
                date: '2030-01-02',
                description: 'Вторая заявка',
                comment: null,
                status: 'PENDING',
            },
        ];
        const mutations: string[] = [];
        const errors: string[] = [];
        page.on('pageerror', (error) => errors.push(error.message));
        await page.route('**/api/**', async (route) => {
            const path = new URL(route.request().url()).pathname;
            if (path === '/api/account')
                return route.fulfill({
                    json: {
                        ...driver,
                        email: 'driver@demo.test',
                        phone: '+996555123456',
                        language,
                        roles: ['CLIENT', 'DRIVER'],
                        vehicle,
                    },
                });
            if (path === '/api/csrf')
                return route.fulfill({ json: { token: 'token', headerName: 'X-CSRF-TOKEN' } });
            if (path === '/api/free-transports/transport') return route.fulfill({ json: publication });
            if (path === '/api/free-transports/transport/requests')
                return route.fulfill({
                    json: { items: rows, page: 0, size: 20, totalElements: rows.length },
                });
            if (path === '/api/free-transport-requests/first/contacts')
                return route.fulfill({
                    json: {
                        client: { ...customer, phone: '+996555000111' },
                        driver: { ...driver, phone: '+996555123456' },
                        licensePlate: '01 KG 123',
                    },
                });
            if (route.request().method() === 'POST') {
                expect(route.request().headers()['x-csrf-token']).toBe('token');
                mutations.push(path);
                if (path.endsWith('/accept')) {
                    rows[0].status = 'ACCEPTED';
                    rows[1].status = 'CLOSED';
                    publication.status = 'BOOKED';
                    publication.active = false;
                } else if (path.endsWith('/cancel')) rows[0].status = 'CANCELLED';
                else throw new Error(`Unexpected mutation: ${path}`);
                return route.fulfill({ json: rows[0] });
            }
            return route.fulfill({ json: { items: [], page: 0, size: 20, totalElements: 0 } });
        });
        await page.goto('/details.html?type=free-transport&id=transport');
        const first = page.locator('#request-first');
        await expect(first).toBeVisible();
        await expect(page.locator('a[href="tel:+996555000111"]')).toHaveCount(0);
        await first.locator('.sg-btn--primary').click();
        await expect(page.locator('dialog')).toBeVisible();
        expect(mutations).toHaveLength(0);
        await page.locator('dialog .sg-btn--primary').click();
        await expect(first.locator('.sg-status--success')).toBeVisible();
        await expect(page.locator('#request-second .sg-status--muted')).toBeVisible();
        await first
            .locator('button')
            .filter({ has: page.locator('svg') })
            .click();
        await expect(page.locator('a[href="tel:+996555000111"]')).toBeVisible();
        await first.locator('.sg-btn--danger').click();
        await page.locator('dialog .sg-btn--primary').click();
        await expect(first.locator('.sg-status--muted')).toBeVisible();
        await expect(page.locator('a[href="tel:+996555000111"]')).toHaveCount(0);
        expect(mutations).toEqual([
            '/api/free-transport-requests/first/accept',
            '/api/free-transport-requests/first/cancel',
        ]);
        expect(errors).toEqual([]);
        expect(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)).toBe(false);
    });
}
