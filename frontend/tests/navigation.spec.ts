import { expect, test, type Page } from '@playwright/test';

const account = {
    id: 'user-1',
    name: 'Ян',
    email: 'driver1@demo.test',
    phone: '+996555123456',
    language: 'ru',
    roles: ['CLIENT', 'DRIVER'],
    vehicle: {
        id: 'car-1',
        type: 'CAR',
        brand: 'Toyota',
        model: 'Camry',
        color: 'Белый',
        passengerCapacity: 4,
        licensePlate: '01 KG 123',
        loadCapacityKg: null,
        bodyType: null,
    },
};
const place = {
    label: 'Бишкек, Кыргызстан',
    localityName: 'Бишкек',
    localityKey: 'bishkek',
    latitude: 42.87,
    longitude: 74.6,
};
const future = () => new Date(Date.now() + 86400000 * 3).toISOString().slice(0, 10);
async function mockApi(page: Page, authenticated = true) {
    let signedIn = authenticated;
    const errors: string[] = [];
    page.on('pageerror', (error) => errors.push(error.message));
    await page.route('**/api/**', async (route) => {
        const url = new URL(route.request().url());
        if (url.pathname === '/api/account') {
            await new Promise((resolve) => setTimeout(resolve, 250));
            return route.fulfill({
                status: signedIn ? 200 : 401,
                json: signedIn ? account : { code: 'authentication_required' },
            });
        }
        if (url.pathname === '/api/csrf')
            return route.fulfill({ json: { headerName: 'X-CSRF-TOKEN', token: 'test-csrf' } });
        if (url.pathname === '/api/auth/login') {
            signedIn = true;
            return route.fulfill({ status: 204 });
        }
        if (url.pathname === '/api/auth/logout') {
            signedIn = false;
            return route.fulfill({ status: 204 });
        }
        if (url.pathname === '/api/account/language')
            return route.fulfill({ json: { ...account, language: route.request().postDataJSON().language } });
        if (url.pathname === '/api/maps/places') return route.fulfill({ json: { items: [place] } });
        if (url.pathname === '/api/users/user-1')
            return route.fulfill({
                json: {
                    id: account.id,
                    name: account.name,
                    registeredAt: '2026-01-01T10:00:00+06:00',
                    vehicle: { type: 'CAR', brand: 'Toyota' },
                    rating: null,
                    reviewsCount: 0,
                    completedTransports: 0,
                },
            });
        if (url.pathname.endsWith('/reviews'))
            return route.fulfill({
                json: { items: [], page: 0, size: 10, totalElements: 0, rating: { average: null, count: 0 } },
            });
        return route.fulfill({ json: { items: [], page: 0, size: 9, totalElements: 0 } });
    });
    return errors;
}

test('guest profile waits for account and returns after login without a document reload', async ({
    page,
}) => {
    const errors = await mockApi(page, false);
    await page.goto('/profile.html');
    await expect(page.locator('.profile-identity')).toHaveCount(0);
    await expect(page).toHaveURL(/login\.html\?next=/);
    await page.locator('#login-email').fill(account.email);
    await page.locator('#login-password').fill('qwer');
    await page.locator('#login-form button[type=submit]').click();
    await expect(page.locator('.profile-identity')).toBeVisible();
    await page.evaluate(() => Object.assign(window, { navigationMarker: 42 }));
    await page.locator('[data-nav="search"]:visible').click();
    await expect(page.locator('#search-from')).toBeVisible();
    expect(
        await page.evaluate(() => (window as unknown as { navigationMarker: number }).navigationMarker),
    ).toBe(42);
    await page.goBack();
    await expect(page.locator('.profile-identity')).toBeVisible();
    await expect(page.locator('#login-form')).toHaveCount(0);
    expect(errors).toEqual([]);
});

test('account error never renders guest login or private profile', async ({ page }) => {
    await mockApi(page);
    await page.route('**/api/account', (route) =>
        route.fulfill({ status: 503, json: { code: 'request_failed' } }),
    );
    await page.goto('/profile.html');
    await expect(page.locator('.sg-state--error')).toBeVisible();
    await expect(page.locator('.profile-identity, #login-form')).toHaveCount(0);
});

test('search uses selected places, swaps fields and sends parcel mode', async ({ page }) => {
    const errors = await mockApi(page);
    await page.goto('/?view=search');
    await page.locator('#search-from').fill('Бишкек');
    await page.getByRole('option', { name: place.label }).click();
    await page.locator('#search-swap').click();
    await expect(page.locator('#search-to')).toHaveValue(place.label);
    await expect(page.locator('#search-from')).toHaveValue('');
    const response = page.waitForRequest(
        (request) =>
            new URL(request.url()).pathname === '/api/trips' &&
            new URL(request.url()).searchParams.get('mode') === 'parcel',
    );
    await page.locator('[data-mode="parcel"]').click();
    await response;
    expect(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)).toBe(false);
    expect(errors).toEqual([]);
});

test('free transport draft survives API failure, language switch and navigation', async ({ page }) => {
    const errors = await mockApi(page);
    await page.addInitScript(() => localStorage.setItem('sapargo.role.user-1', 'driver'));
    let posts = 0;
    await page.route('**/api/free-transports', async (route) => {
        if (route.request().method() !== 'POST') return route.fallback();
        posts++;
        const body = route.request().postDataJSON();
        expect(body.mode).toBe('AREA');
        expect(body.from).toBeNull();
        expect(body.price).toBeNull();
        expect(body.area.localityKey).toBe(place.localityKey);
        expect(body.availableFrom).toMatch(/\+06:00$/);
        expect(route.request().headers()['x-csrf-token']).toBe('test-csrf');
        return route.fulfill({ status: 503, json: { code: 'request_failed' } });
    });
    await page.goto('/create.html?type=free-transport');
    await page.locator('#free-transport-mode').selectOption('AREA');
    await page.locator('#free-transport-area').fill('Бишкек');
    await page.getByRole('option', { name: place.label }).click();
    await page.locator('#free-transport-availableFrom').fill(future());
    await page.locator('#free-transport-availableFrom-time').fill('10:00');
    await page.locator('#free-transport-availableUntil').fill(future());
    await page.locator('#free-transport-availableUntil-time').fill('18:00');
    await page.locator('#free-transport-priceUnit').selectOption('NEGOTIABLE');
    await page.locator('#free-transport-conditions').fill('Аккуратная перевозка');
    await page.locator('#free-transport-form button[type=submit]').click();
    await expect(page.locator('.sg-form-alert')).toBeVisible();
    expect(posts).toBe(1);
    await expect(page.locator('#free-transport-conditions')).toHaveValue('Аккуратная перевозка');
    await page.locator('[data-nav="profile"]:visible').click();
    await expect(page.locator('.profile-identity')).toBeVisible();
    await page.goBack();
    await expect(page.locator('#free-transport-conditions')).toHaveValue('Аккуратная перевозка');
    if ((await page.locator('[data-language="ky"]:visible').count()) === 0)
        await page.locator('.sg-header__menu').click();
    await page.locator('[data-language="ky"]:visible').click();
    if (await page.locator('dialog').count()) await page.keyboard.press('Escape');
    await expect(page.locator('#free-transport-conditions')).toHaveValue('Аккуратная перевозка');
    expect(errors).toEqual([]);
});

for (const url of [
    '/',
    '/?view=my',
    '/?view=search',
    '/profile.html',
    '/user.html?id=user-1',
    '/login.html',
    '/register.html',
    '/create.html',
    '/create.html?type=parcel',
    '/create.html?type=cargo',
    '/create.html?type=ride',
    '/animals.html',
    '/notifications.html',
    '/favorites.html',
    '/forgot-password.html',
    '/reset-password.html',
    '/admin.html',
]) {
    test(`page ${url} renders without untranslated keys or horizontal overflow`, async ({ page }) => {
        const errors = await mockApi(page);
        await page.goto(url);
        await expect(page.locator('main')).toBeVisible();
        await expect(page.locator('.sg-spinner')).toHaveCount(0);
        const text = await page.locator('main').innerText();
        expect(text, url).not.toMatch(
            /\b(?:future|fields|create|dashboard|profileUi|freeTransport|my|card|reviews)\.[a-zA-Z][\w.]+/,
        );
        expect(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), url).toBe(false);
        expect(errors).toEqual([]);
    });
}

test('animal draft survives reload', async ({ page }) => {
    await mockApi(page);
    await page.goto('/animals.html');
    await page.locator('#animal-type').selectOption('HORSE');
    await page.locator('#animal-date').fill(future());
    await page.locator('#animal-vehicle').selectOption('TRUCK');
    await page.reload();
    await expect(page.locator('#animal-type')).toHaveValue('HORSE');
    await expect(page.locator('#animal-date')).toHaveValue(future().split('-').reverse().join('.'));
    await expect(page.locator('#animal-vehicle')).toHaveValue('TRUCK');
});

test('client without a vehicle has no driver switch or driver publication form', async ({ page }) => {
    await mockApi(page);
    await page.route('**/api/account', (route) =>
        route.fulfill({ json: { ...account, roles: ['CLIENT'], vehicle: null } }),
    );
    await page.goto('/create.html');
    await expect(page.locator('.create-chooser')).toBeVisible();
    await expect(page.locator('[data-role-choice]')).toHaveCount(0);
    await page.goto('/create.html?type=free-transport');
    await expect(page.locator('main a[href="/profile.html#vehicle"]')).toBeVisible();
    await expect(page.locator('#free-transport-form')).toHaveCount(0);
});

test('address text must be selected and suggestions work with the keyboard', async ({ page }) => {
    await mockApi(page);
    await page.goto('/?view=search');
    const from = page.locator('#search-from');
    await from.fill('Бишкек');
    await expect(page.getByRole('option', { name: place.label })).toBeVisible();
    await page.locator('#search-form button[type=submit]').click();
    await expect(from).toHaveAttribute('aria-invalid', 'true');
    await from.focus();
    await expect(page.getByRole('option', { name: place.label })).toBeVisible();
    await from.press('ArrowDown');
    await from.press('Enter');
    await expect(from).toHaveValue(place.label);
    await page.locator('#search-form button[type=submit]').click();
    await expect(page).toHaveURL(/fromKey=bishkek/);
    await expect(from).toHaveAttribute('aria-invalid', 'false');
});

test('search restores filters on reload and back, and clears passenger filters for parcels', async ({
    page,
}) => {
    await mockApi(page);
    await page.goto('/?view=search&mode=passenger&minSeats=2&maxPrice=500');
    await expect(page.locator('#search-minSeats')).toHaveValue('2');
    await page.reload();
    await expect(page.locator('#search-maxPrice')).toHaveValue('500');
    const parcelRequest = page.waitForRequest((request) => {
        const url = new URL(request.url());
        return url.pathname === '/api/trips' && url.searchParams.get('mode') === 'parcel';
    });
    await page.locator('[data-mode="parcel"]').click();
    const url = new URL((await parcelRequest).url());
    expect(url.searchParams.has('minSeats')).toBe(false);
    expect(url.searchParams.has('maxPrice')).toBe(false);
    await page.goBack();
    await expect(page.locator('#search-minSeats')).toHaveValue('2');
    await expect(page.locator('#search-maxPrice')).toHaveValue('500');
});

test('free transport limits condition input to 1000 characters', async ({ page }) => {
    await mockApi(page);
    await page.addInitScript(() => localStorage.setItem('sapargo.role.user-1', 'driver'));
    let posts = 0;
    await page.route('**/api/free-transports', (route) => {
        if (route.request().method() === 'POST') posts++;
        return route.fallback();
    });
    await page.goto('/create.html?type=free-transport');
    const conditions = page.locator('#free-transport-conditions');
    await conditions.fill('а'.repeat(1001));
    await expect(conditions).toHaveValue('а'.repeat(1000));
    expect(posts).toBe(0);
});

test('photo picker rejects unsupported files and keeps local preview after language change', async ({
    page,
}) => {
    await mockApi(page);
    await page.goto('/profile.html');
    await page.locator('.profile-photo-preview summary').click();
    const picker = page.locator('.photo-picker').first();
    await picker.locator('input[type=file]').setInputFiles({
        name: 'notes.txt',
        mimeType: 'text/plain',
        buffer: Buffer.from('text'),
    });
    await expect(picker.locator('[role=alert]')).toBeVisible();
    await expect(picker.locator('img')).toHaveCount(0);
    await picker.locator('input[type=file]').setInputFiles({
        name: 'avatar.png',
        mimeType: 'image/png',
        buffer: Buffer.from(
            'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Y9ZkVQAAAAASUVORK5CYII=',
            'base64',
        ),
    });
    await expect(picker.locator('img')).toHaveCount(1);
    if ((await page.locator('[data-language="ky"]:visible').count()) === 0)
        await page.locator('.sg-header__menu').click();
    await page.locator('[data-language="ky"]:visible').click();
    if (await page.locator('dialog').count()) await page.keyboard.press('Escape');
    await expect(picker.locator('img')).toHaveCount(1);
    await picker.locator('.photo-picker__remove').click();
    await expect(picker.locator('img')).toHaveCount(0);
});
