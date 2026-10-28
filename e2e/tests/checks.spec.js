const { test, expect, keyed, status, json, change, fill, open, details, choosePlace, confirm, noOverflow, selectLanguage } = require('../support/scenario');

test('Отмена подтверждённого участия освобождает место один раз @cancel', async ({ scenario }) => {
    const driver = await scenario.actor('Водитель', 'CAR');
    const passenger = await scenario.actor('Пассажир');
    const trip = await scenario.create(driver, 'trip', { seats: 1 });
    await details(passenger, trip);
    const request = await change(passenger.page, `/api/trips/${trip.id}/passenger-requests`, () => keyed(passenger.page, 'details.passenger.send').click(), 201);
    await status(passenger.page, 'passenger', 'PENDING');
    await details(driver, trip);
    await change(driver.page, `/api/passenger-requests/${request.id}/confirm`, () => keyed(driver.page, 'details.manage.confirm').click());
    await status(driver.page, 'passenger', 'CONFIRMED');
    expect((await json(driver, `/api/trips/${trip.id}`)).availableSeats).toBe(0);
    await details(passenger, trip);
    await change(passenger.page, `/api/passenger-requests/${request.id}/cancel`, () => confirm(passenger.page, 'details.passenger.cancel'));
    await status(passenger.page, 'passenger', 'CANCELLED');
    expect((await json(passenger, `/api/trips/${trip.id}`)).availableSeats).toBe(1);
    await expect(keyed(passenger.page, 'details.contacts.show')).toHaveCount(0);
    const csrf = await json(passenger, '/api/csrf');
    const repeated = await passenger.context.request.post(`/api/passenger-requests/${request.id}/cancel`, { headers: { [csrf.headerName]: csrf.token } });
    expect(repeated.status()).toBe(200);
    expect((await json(passenger, `/api/trips/${trip.id}`)).availableSeats).toBe(1);
    await details(driver, trip);
    await status(driver.page, 'passenger', 'CANCELLED');
    await change(driver.page, `/api/trips/${trip.id}/cancel`, () => confirm(driver.page, 'details.manage.cancelTrip'));
    await status(driver.page.locator('.details-head'), 'trip', 'CANCELLED');
});

test('Форма сохраняет поля при смене языка и сбое маршрута @form', async ({ scenario }) => {
    const driver = await scenario.actor('Водитель', 'CAR');
    const page = driver.page;
    await open(driver, '/create.html?type=trip');
    await expect(page.locator('#trip-form')).toBeVisible();
    await page.route('**/api/maps/route?**', route => route.fulfill({ status: 503, contentType: 'application/json', body: JSON.stringify({ code: 'map_unavailable' }) }));
    const from = await choosePlace(page, '#trip-from', 'Бишкек', 'kg:bishkek');
    const to = await choosePlace(page, '#trip-to', 'Нарын', 'kg:naryn');
    await page.locator('#trip-form .create-map-disclosure > summary').click();
    await expect(page.locator('#trip-map .map-info')).toContainText(/недоступен|жеткиликсиз/);
    await fill(page, '#trip-date', scenario.date);
    await fill(page, '#trip-time', '18:00');
    await fill(page, '#trip-price', 700);
    await fill(page, '#trip-comment', 'Описание сохраняется при переключении языка');
    const language = scenario.language === 'ru' ? 'ky' : 'ru';
    const updated = await change(page, '/api/account/language', () => selectLanguage(page, language));
    expect(updated.language).toBe(language);
    await expect(page.locator('html')).toHaveAttribute('lang', language);
    await expect(page.locator('#trip-from')).toHaveValue(from.label);
    await expect(page.locator('#trip-to')).toHaveValue(to.label);
    await expect(page.locator('#trip-price')).toHaveValue('700');
    await expect(page.locator('#trip-comment')).toHaveValue('Описание сохраняется при переключении языка');
    await noOverflow(page);
    await change(page, '/api/trips', () => page.locator('#trip-form [type="submit"]').click(), 201, { readBody: false });
    await expect(page).toHaveURL(/\/details\.html\?type=trip&id=[0-9a-f-]{36}/);
    await expect(page.locator('.details-layout')).toBeVisible();
    const trip = await json(driver, `/api/trips/${new URL(page.url()).searchParams.get('id')}`);
    expect(trip.from).toEqual(from);
    expect(trip.to).toEqual(to);
    await scenario.logout(driver);
    await scenario.login(driver);
    await expect(page.locator('html')).toHaveAttribute('lang', language);
    const saved = await json(driver, `/api/trips/${trip.id}`);
    expect(saved.comment).toBe('Описание сохраняется при переключении языка');
    await details(driver, { ...trip, kind: 'trip' });
    await change(page, `/api/trips/${trip.id}/cancel`, () => confirm(page, 'details.manage.cancelTrip'));
    await status(page.locator('.details-head'), 'trip', 'CANCELLED');
});

test('Поиск сохраняет фильтры, считает быстрые даты по Бишкеку и работает на 360 px @search-filters', async ({ scenario }) => {
    const passenger = await scenario.actor('Водитель в режиме клиента', 'CAR');
    const page = passenger.page;
    await page.locator('[data-role-choice="client"]:visible').first().click();
    await open(passenger, '/?view=search');
    await noOverflow(page);

    await expect(page.locator('#search-min-seats-field')).toBeVisible();
    await expect(page.locator('#search-max-price-field')).toBeVisible();
    await expect(page.locator('#search-vehicle-field')).toBeVisible();

    const today = await page.evaluate(() => new Date(Date.now() + 6 * 60 * 60 * 1000).toISOString().slice(0, 10));
    const tomorrow = await page.evaluate(day => {
        const value = new Date(`${day}T00:00:00.000Z`);
        value.setUTCDate(value.getUTCDate() + 1);
        return value.toISOString().slice(0, 10);
    }, today);
    await page.locator('#search-today').click();
    await expect(page.locator('#search-date')).toHaveValue(today);
    await page.locator('#search-tomorrow').click();
    await expect(page.locator('#search-date')).toHaveValue(tomorrow);

    await choosePlace(page, '#search-from', 'Бишкек', 'kg:bishkek');
    await choosePlace(page, '#search-to', 'Нарын', 'kg:naryn');
    await fill(page, '#search-min-seats', '4');
    await fill(page, '#search-max-price', '600');
    await page.locator('#search-vehicle').selectOption('MINIVAN');

    const waitForPassengerSearch = (maxPrice) => page.waitForResponse(response => {
        const url = new URL(response.url());
        return url.pathname === '/api/trips'
            && url.searchParams.get('minSeats') === '4'
            && url.searchParams.get('maxPrice') === String(maxPrice)
            && url.searchParams.get('vehicleType') === 'MINIVAN';
    });
    const firstSearch = waitForPassengerSearch(600);
    await page.locator('#search-submit').click();
    expect((await firstSearch).status()).toBe(200);
    await expect(page).toHaveURL(/minSeats=4/);
    await expect(page).toHaveURL(/maxPrice=600/);

    await fill(page, '#search-max-price', '500');
    const secondSearch = waitForPassengerSearch(500);
    await page.locator('#search-submit').click();
    expect((await secondSearch).status()).toBe(200);

    const reloadSearch = waitForPassengerSearch(500);
    await page.reload();
    expect((await reloadSearch).status()).toBe(200);
    await expect(page.locator('#search-min-seats')).toHaveValue('4');
    await expect(page.locator('#search-max-price')).toHaveValue('500');
    await expect(page.locator('#search-vehicle')).toHaveValue('MINIVAN');
    await noOverflow(page);

    const previousSearch = waitForPassengerSearch(600);
    await page.goBack();
    expect((await previousSearch).status()).toBe(200);
    await expect(page.locator('#search-max-price')).toHaveValue('600');

    const parcelSearch = page.waitForResponse(response => {
        const url = new URL(response.url());
        return url.pathname === '/api/trips'
            && url.searchParams.get('mode') === 'parcel'
            && url.searchParams.get('vehicleType') === 'MINIVAN'
            && !url.searchParams.has('minSeats')
            && !url.searchParams.has('maxPrice');
    });
    await page.locator('[data-mode="parcel"]').click();
    expect((await parcelSearch).status()).toBe(200);
    await expect(page.locator('#search-min-seats-field')).toBeHidden();
    await expect(page.locator('#search-max-price-field')).toBeHidden();
    expect(new URL(page.url()).searchParams.has('minSeats')).toBe(false);
    expect(new URL(page.url()).searchParams.has('maxPrice')).toBe(false);

    await expect(page.locator('[data-mode="cargo"]')).toBeHidden();
    await page.locator('[data-role-choice="driver"]:visible').first().click();
    await page.locator('[data-mode="cargo"]').click();
    const cargoTypes = await page.locator('#search-vehicle option').evaluateAll(options => options.map(option => option.value));
    expect(cargoTypes).toEqual(['', 'PORTER', 'GAZELLE', 'TRUCK']);
    await expect(page.locator('#search-min-seats-field')).toBeHidden();
    await expect(page.locator('#search-max-price-field')).toBeHidden();
    await noOverflow(page);
});


test('Блоки главной загружаются независимо, ошибка направлений не ломает страницу @home-blocks', async ({ scenario }) => {
    const passenger = await scenario.actor('Пассажир');
    const page = passenger.page;
    await page.route('**/api/directions/popular', route => route.fulfill({
        status: 503,
        contentType: 'application/json',
        body: JSON.stringify({ code: 'service_unavailable' })
    }));

    const tripsResponse = page.waitForResponse(response => {
        const url = new URL(response.url());
        return url.pathname === '/api/trips' && url.searchParams.get('size') === '2';
    });
    const ordersResponse = page.waitForResponse(response => new URL(response.url()).pathname === '/api/my/passenger-requests');
    await open(passenger, '/');
    expect((await tripsResponse).status()).toBe(200);
    expect((await ordersResponse).status()).toBe(200);

    await expect(page.locator('#home-directions .sg-state--error')).toBeVisible();
    await expect(page.locator('#home-discover')).toBeVisible();
    await expect(page.locator('#home-discover .sg-state--error')).toHaveCount(0);
    await expect(page.locator('#home-orders .sg-state--empty')).toBeVisible();
    await expect(page.locator('#search-page')).toBeHidden();
    await expect(page.locator('#home-services a')).toHaveCount(4);
    await noOverflow(page);
});

test('Популярное направление открывает поиск с заполненными пунктами и ближайшей датой @popular-direction-search', async ({ scenario }) => {
    const passenger = await scenario.actor('Пассажир');
    const page = passenger.page;
    await page.route('**/api/directions/popular', route => route.fulfill({
        json: {
            items: [{
                from: { localityKey: 'kg:bishkek', localityName: 'Бишкек' },
                to: { localityKey: 'kg:naryn', localityName: 'Нарын' },
                publicationCount: 5
            }, {
                from: { localityKey: 'kg:bishkek', localityName: 'Бишкек' },
                to: { localityKey: 'kg:bishkek', localityName: 'Бишкек' },
                publicationCount: 3
            }]
        }
    }));

    const today = await page.evaluate(() => new Date(Date.now() + 6 * 60 * 60 * 1000).toISOString().slice(0, 10));
    const departureAfterTomorrow = await page.evaluate(day => {
        const value = new Date(`${day}T00:00:00.000Z`);
        value.setUTCDate(value.getUTCDate() + 2);
        return value.toISOString().slice(0, 10);
    }, today);
    const tomorrow = await page.evaluate(day => {
        const value = new Date(`${day}T00:00:00.000Z`);
        value.setUTCDate(value.getUTCDate() + 1);
        return value.toISOString().slice(0, 10);
    }, today);
    const matchesRouteWithoutDate = url => url.searchParams.has('fromLocalityKey')
        && url.searchParams.has('toLocalityKey') && !url.searchParams.has('date');
    const nearestDateFor = url => url.searchParams.get('toLocalityKey') === 'kg:naryn'
        ? tomorrow : departureAfterTomorrow;
    await page.route('**/api/trips?**', async route => {
        const url = new URL(route.request().url());
        if (!matchesRouteWithoutDate(url)) return route.continue();
        if (url.searchParams.get('mode') === 'passenger') {
            return route.fulfill({ json: {
                    items: [{ departureAt: `${nearestDateFor(url)}T15:00:00+06:00` }],
                    page: 0, size: 1, totalElements: 1
                } });
        }
        return route.fulfill({ json: { items: [], page: 0, size: 1, totalElements: 0 } });
    });
    await page.route('**/api/cargo-requests?**', async route => {
        const url = new URL(route.request().url());
        if (!matchesRouteWithoutDate(url)) return route.continue();
        return route.fulfill({ json: { items: [], page: 0, size: 1, totalElements: 0 } });
    });

    await open(passenger, '/');
    const direction = page.locator('.feed-direction-card').first();
    await expect(direction).toBeVisible();
    const cardStyle = await direction.evaluate(element => ({
        radius: getComputedStyle(element).borderTopLeftRadius,
        routeWrap: getComputedStyle(element.querySelector('.feed-direction-card__route span')).overflowWrap
    }));
    expect(cardStyle.radius).not.toBe('0px');
    expect(['break-word', 'anywhere']).toContain(cardStyle.routeWrap);
    await noOverflow(page);

    const searchResponse = page.waitForResponse(response => {
        const url = new URL(response.url());
        return url.pathname === '/api/trips'
            && url.searchParams.get('fromLocalityKey') === 'kg:bishkek'
            && url.searchParams.get('toLocalityKey') === 'kg:naryn'
            && url.searchParams.get('date') === tomorrow;
    });
    await direction.click();
    expect((await searchResponse).status()).toBe(200);
    await expect(page.locator('#search-from')).toHaveValue('Бишкек');
    await expect(page.locator('#search-to')).toHaveValue('Нарын');
    await expect(page.locator('#search-date')).toHaveValue(tomorrow);
    await expect(page.locator('[data-mode="passenger"]')).toHaveAttribute('aria-checked', 'true');
    await noOverflow(page);

    await page.goBack();
    const sameTownDirection = page.locator('.feed-direction-card[aria-label="Бишкек → Бишкек"]');
    await expect(sameTownDirection).toBeVisible();
    const sameTownSearchResponse = page.waitForResponse(response => {
        const url = new URL(response.url());
        return url.pathname === '/api/trips'
            && url.searchParams.get('fromLocalityKey') === 'kg:bishkek'
            && url.searchParams.get('toLocalityKey') === 'kg:bishkek'
            && url.searchParams.get('date') === departureAfterTomorrow;
    });
    await sameTownDirection.click();
    expect((await sameTownSearchResponse).status()).toBe(200);
    await expect(page.locator('#search-from')).toHaveValue('Бишкек');
    await expect(page.locator('#search-to')).toHaveValue('Бишкек');
    await expect(page.locator('#search-date')).toHaveValue(departureAfterTomorrow);
});

test('Сброс очищает фильтры, поиск и главная остаются отдельными страницами @search-reset-home', async ({ scenario }) => {
    const passenger = await scenario.actor('Пассажир');
    const page = passenger.page;
    const today = await page.evaluate(() => new Date(Date.now() + 6 * 60 * 60 * 1000).toISOString().slice(0, 10));
    const date = await page.evaluate(day => {
        const value = new Date(`${day}T00:00:00.000Z`);
        value.setUTCDate(value.getUTCDate() + 1);
        return value.toISOString().slice(0, 10);
    }, today);
    const params = new URLSearchParams({
        mode: 'passenger',
        fromKey: 'kg:bishkek', fromLabel: 'Бишкек', fromName: 'Бишкек',
        toKey: 'kg:naryn', toLabel: 'Нарын', toName: 'Нарын',
        date
    });
    await open(passenger, `/?${params.toString()}`);
    await expect(page.locator('#search-reset')).toBeVisible();
    await page.locator('#search-reset').click();

    await expect(page).toHaveURL(/view=search/);
    const query = new URL(page.url()).searchParams;
    expect([...query.keys()].sort()).toEqual(['mode', 'view']);
    await expect(page.locator('#search-from')).toHaveValue('');
    await expect(page.locator('#search-to')).toHaveValue('');
    await expect(page.locator('#search-date')).toHaveValue('');
    await expect(page.locator('#search-page')).toBeVisible();
    await expect(page.locator('#panel-my')).toBeHidden();
    await expect(page.locator('#home-sections')).toBeHidden();
    await page.locator('[data-nav="home"]:visible').first().click();
    await expect(page.locator('#home-sections')).toBeVisible();
    await expect(page.locator('#home-discover')).toBeVisible();
    await expect(page.locator('#home-orders')).toBeVisible();
    await expect(page.locator('#home-directions')).toBeVisible();
    await noOverflow(page);
});
