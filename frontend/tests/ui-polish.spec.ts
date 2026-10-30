import { expect, test, type Page } from '@playwright/test';

const account = {
    id: 'client',
    name: 'Клиент с длинным именем',
    email: 'long.email.for.profile@example.test',
    phone: '+996555123456',
    language: 'ru',
    roles: ['CLIENT'],
    vehicle: null,
};
const driver = { id: 'driver', name: 'Айбек' };
const from = { label: 'Бишкек', localityKey: 'bishkek', localityName: 'Бишкек' };
const to = { label: 'Ош', localityKey: 'osh', localityName: 'Ош' };
const date = new Date(Date.now() + 4 * 86400000).toISOString().slice(0, 10);
const dotted = date.split('-').reverse().join('.');
const trip = {
    id: 'trip-1',
    from,
    to,
    departureAt: `${date}T10:00:00+06:00`,
    driver,
    vehicle: {
        id: 'vehicle',
        type: 'MINIVAN',
        brand: 'Toyota',
        model: 'Noah',
        color: 'Белый',
        passengerCapacity: 6,
    },
    offeredSeats: 4,
    availableSeats: 3,
    pricePerPassenger: '700',
    allowsParcels: true,
    allowsBaggage: true,
    allowsPickupAtAddress: false,
    allowsSmallCargo: false,
    status: 'PUBLISHED',
    acceptingRequests: true,
};
const later = {
    ...trip,
    id: 'trip-2',
    departureAt: `${date}T12:00:00+06:00`,
    vehicle: { ...trip.vehicle, type: 'CAR' },
};
async function mock(page: Page, guest = false, language: 'ru' | 'ky' = 'ru') {
    await page.route('**/api/**', async (route) => {
        const path = new URL(route.request().url()).pathname;
        if (path === '/api/account')
            return route.fulfill({
                status: guest ? 401 : 200,
                json: guest ? { code: 'authentication_required' } : { ...account, language },
            });
        if (path === '/api/account/language')
            return route.fulfill({ json: { ...account, language: route.request().postDataJSON().language } });
        if (path === '/api/csrf')
            return route.fulfill({ json: { headerName: 'X-CSRF-TOKEN', token: 'test' } });
        if (path === '/api/trips')
            return route.fulfill({ json: { items: [trip, later], page: 0, size: 20, totalElements: 2 } });
        if (path === '/api/trips/trip-1') return route.fulfill({ json: trip });
        if (path === '/api/reviews/ratings')
            return route.fulfill({ json: [{ userId: 'driver', average: 4.8, count: 12 }] });
        if (path === '/api/users/client' || path === '/api/users/driver')
            return route.fulfill({
                json: {
                    ...account,
                    registeredAt: '2026-10-28T10:00:00+06:00',
                    vehicle: null,
                    rating: 4.8,
                    reviewsCount: 12,
                    completedTransports: 4,
                },
            });
        if (path === '/api/directions/popular')
            return route.fulfill({ json: { items: [{ from, to, publicationCount: 2 }] } });
        return route.fulfill({
            json: { items: [], page: 0, size: 20, totalElements: 0, rating: { average: null, count: 0 } },
        });
    });
}

test('guest home shows routes and one nearest listing per service, full search keeps other listings', async ({
    page,
}, testInfo) => {
    await mock(page, true);
    await page.goto('/');
    await expect(page.locator('.dashboard-how')).toBeVisible();
    await expect(page.locator('.dashboard-orders')).toHaveCount(0);
    await expect(page.locator('.feed-direction-card')).toHaveCount(1);
    const section = page
        .locator('.dashboard-discover')
        .filter({ has: page.getByRole('heading', { name: 'Поездки', exact: true }) });
    await expect(section.locator('.feed-card')).toHaveCount(1);
    await expect(section.locator('.feed-card__details')).toHaveAttribute(
        'href',
        '/details.html?type=trip&id=trip-1',
    );
    await page.screenshot({ path: testInfo.outputPath('guest-home.png'), fullPage: true });
    await section.getByRole('link', { name: 'Смотреть все' }).click();
    await expect(page.locator('#results .feed-card')).toHaveCount(2);
});

test('manual calendar input rejects impossible dates, selected date survives reload and keyboard close returns focus', async ({
    page,
}, testInfo) => {
    await mock(page);
    await page.goto('/?view=search');
    await page.locator('#search-date').fill('31.02.2027');
    await page.locator('#search-submit').click();
    await expect(page.locator('#search-date')).toHaveAttribute('aria-invalid', 'true');
    await expect(page).not.toHaveURL(/date=/);
    await page.locator('#search-date').fill('');
    await page.locator('#search-date').pressSequentially(dotted.replace(/\./g, ''));
    await expect(page.locator('#search-date')).toHaveValue(dotted);
    await page.locator('#search-submit').click();
    await expect(page).toHaveURL(new RegExp(`date=${date}`));
    await page.reload();
    await expect(page.locator('#search-date')).toHaveValue(dotted);
    const open = page.getByRole('button', { name: 'Выбрать дату', exact: true });
    await open.click();
    await expect(page.getByRole('dialog')).toBeVisible();
    await page.screenshot({ path: testInfo.outputPath('calendar.png') });
    await page.keyboard.press('Escape');
    await expect(open).toBeFocused();
    await open.click();
    await page.getByRole('button', { name: dotted, exact: true }).click();
    await expect(page.getByRole('dialog')).toHaveCount(0);
    await expect(page.locator('#search-date')).toHaveValue(dotted);
});

test('collapsed filters show applied values and reset clears them', async ({ page }) => {
    await mock(page);
    await page.goto('/?view=search&minSeats=2&maxPrice=900&vehicleType=MINIVAN');
    await expect(page.locator('#extra-filters')).toBeHidden();
    await expect(page.locator('.search-applied')).toContainText('900');
    await page.getByRole('button', { name: 'Ещё фильтры' }).click();
    await expect(page.locator('#search-minSeats')).toHaveValue('2');
    await page.getByRole('button', { name: 'Скрыть фильтры' }).click();
    await expect(page.locator('.search-applied')).toContainText('900');
    await page.getByRole('button', { name: 'Сбросить поиск', exact: true }).click();
    await expect(page.locator('.search-applied')).toBeEmpty();
});

test('card whitespace opens details while rating opens reviews', async ({ page }) => {
    await mock(page);
    await page.goto('/?view=search');
    await page.locator('#results .feed-card').first().locator('.review-rating').click();
    await expect(page).toHaveURL(/user.html\?id=driver#reviews/);
    await page.goBack();
    await page
        .locator('#results .feed-card')
        .first()
        .click({ position: { x: 12, y: 12 } });
    await expect(page).toHaveURL(/details.html\?type=trip&id=trip-1/);
});

test('booking creates one pending request and clearly asks for driver confirmation', async ({ page }) => {
    await mock(page);
    let posts = 0;
    await page.route('**/api/trips/trip-1/passenger-requests', async (route) => {
        posts++;
        await new Promise((resolve) => setTimeout(resolve, 300));
        await route.fulfill({ status: 201, json: { id: 'request', status: 'PENDING' } });
    });
    await page.route('**/api/my/passenger-requests*', (route) =>
        route.fulfill({
            json: {
                items: posts ? [{ id: 'request', tripId: 'trip-1', status: 'PENDING' }] : [],
                page: 0,
                size: 20,
                totalElements: posts ? 1 : 0,
            },
        }),
    );
    await page.goto('/details.html?type=trip&id=trip-1');
    await expect(page.getByText('Нужно подтверждение водителя')).toBeVisible();
    const button = page.getByRole('button', { name: 'Забронировать', exact: true });
    await button.click();
    await expect(button).toBeDisabled();
    await expect(button).toHaveCount(0);
    expect(posts).toBe(1);
    await expect(page.locator('.sg-status--waiting')).toBeVisible();
});

test('profile keeps short registration date, separate email, settings and bottom navigation', async ({
    page,
}, testInfo) => {
    await mock(page);
    await page.goto('/profile.html');
    await expect(page.locator('.profile-since')).toHaveText('С нами с 28.10.2026');
    await page.screenshot({ path: testInfo.outputPath('profile.png'), fullPage: true });
    await expect(page.locator('.profile-email')).toContainText(`Email: ${account.email}`);
    await page.locator('.profile-page-heading').getByRole('link').click();
    await expect(page.locator('#settings')).toHaveAttribute('open', '');
    expect(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)).toBe(false);
});

test('animal search stays explicitly unavailable and supports Kyrgyz calendar', async ({ page }) => {
    await mock(page);
    await page.goto('/?view=search');
    await page.getByRole('link', { name: 'Животные', exact: true }).click();
    await expect(page).toHaveURL(/animals.html\?view=search/);
    await expect(page.locator('.account-form__actions button')).toBeDisabled();
    if (!(await page.locator('[data-language=ky]:visible').count()))
        await page.locator('.sg-header__menu').click();
    await page.locator('[data-language=ky]:visible').click();
    if (await page.getByRole('dialog').count()) await page.keyboard.press('Escape');
    await page.getByRole('button', { name: 'Күндү тандоо' }).click();
    await expect(page.getByRole('dialog')).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)).toBe(false);
});

for (const url of [
    '/',
    '/?view=search',
    '/profile.html',
    '/details.html?type=trip&id=trip-1',
    '/animals.html?view=search',
]) {
    test(`Kyrgyz interface fits the screen: ${url}`, async ({ page }) => {
        await mock(page, false, 'ky');
        await page.goto(url);
        await expect(page.locator('main')).toBeVisible();
        await expect(page.locator('.sg-spinner')).toHaveCount(0);
        const text = await page.locator('main').innerText();
        expect(text).not.toMatch(/\b(?:calendar|date|dashboard|search|profileUi|future)\.[a-zA-Z][\w.]+/);
        expect(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth)).toBe(false);
    });
}
