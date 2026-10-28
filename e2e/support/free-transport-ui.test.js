const { createServer } = require('node:http');
const fs = require('node:fs/promises');
const path = require('node:path');
const assert = require('node:assert/strict');
const { test, before, after } = require('node:test');
const { chromium, expect } = require('@playwright/test');

const root = path.resolve(__dirname, '../../src/main/resources/static');
const id = '11111111-1111-4111-8111-111111111111';
const from = { label: 'Бишкек', localityName: 'Бишкек', localityKey: 'kg:bishkek', latitude: 42.8746, longitude: 74.5698 };
const to = { label: 'Каракол', localityName: 'Каракол', localityKey: 'kg:karakol', latitude: 42.4907, longitude: 78.3936 };
const vehicle = { id: 'vehicle', type: 'PORTER', brand: 'Hyundai', model: 'Porter', color: 'Белый', passengerCapacity: 2, loadCapacityKg: '1000.000', bodyType: 'OPEN' };
const driver = { id: 'driver', name: 'Водитель' };
const account = { ...driver, roles: ['CLIENT', 'DRIVER'], email: 'driver@example.test', phone: '+996700123456', language: 'ru', vehicle: { ...vehicle, licensePlate: '01ABC123' } };
const item = { id, driver, vehicle, mode: 'ROUTE', from, to, area: null, availableFrom: '2099-10-21T10:00:00+06:00', availableUntil: '2099-10-21T18:00:00+06:00', conditions: 'Помогу с погрузкой', priceUnit: 'PER_TRIP', price: '1500', status: 'OPEN', active: true, createdAt: '2026-10-21T10:00:00+06:00' };
const data = (items, page = 0, totalElements = items.length) => ({ items, page, size: 9, totalElements });
let browser, base;
const server = createServer(async (req, res) => {
    try {
        const pathname = new URL(req.url, 'http://localhost').pathname;
        const file = path.join(root, pathname === '/' ? 'index.html' : pathname);
        const content = await fs.readFile(file);
        const type = { '.html': 'text/html', '.js': 'text/javascript', '.json': 'application/json', '.css': 'text/css', '.svg': 'image/svg+xml', '.png': 'image/png', '.woff2': 'font/woff2' }[path.extname(file)] || 'application/octet-stream';
        res.writeHead(200, { 'Content-Type': type });
        res.end(content);
    } catch {
        res.writeHead(404);
        res.end();
    }
});
before(async () => {
    await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
    base = `http://127.0.0.1:${server.address().port}`;
    browser = await chromium.launch({ headless: true, executablePath: process.env.E2E_CHROMIUM_PATH, args: ['--disable-gpu'] });
});
after(async () => {
    await browser?.close();
    await new Promise(resolve => server.close(resolve));
});

async function open(t, url, options = {}) {
    const page = await browser.newPage({ viewport: { width: options.width || 1280, height: 800 }, timezoneId: 'America/Los_Angeles' });
    page.setDefaultTimeout(6000);
    const state = { account: options.guest ? null : { ...account, ...options.account }, item: { ...item, ...options.item }, requests: [], errors: [], unknown: [] };
    await page.addInitScript(({ userId, role }) => {
        const key = `sapargo.role.${userId}`;
        if (userId && !localStorage.getItem(key)) localStorage.setItem(key, role);
    }, { userId: state.account?.id, role: options.role || (state.account?.vehicle ? 'driver' : 'client') });
    page.on('pageerror', error => state.errors.push(error.message));
    await page.route('https://**', route => route.abort());
    await page.route('**/api/**', async route => {
        const req = route.request(), url = new URL(req.url()), p = url.pathname;
        state.requests.push({ path: p, method: req.method(), query: Object.fromEntries(url.searchParams), body: req.postData() ? req.postDataJSON() : null });
        if (options.routes?.[p]) return options.routes[p](route, state);
        if (p === '/api/account') return route.fulfill(state.account ? { json: state.account } : { status: 401, json: { code: 'authentication_required' } });
        if (p === '/api/csrf') return route.fulfill({ json: { headerName: 'X-CSRF-TOKEN', token: 'free-ui' } });
        if (p === '/api/account/language' || p === '/api/account/phone') {
            Object.assign(state.account, req.postDataJSON());
            return route.fulfill({ json: state.account });
        }
        if (p === '/api/maps/places') return route.fulfill({ json: { items: [url.searchParams.get('q').includes('Каракол') ? to : from] } });
        if (p === '/api/maps/route') return route.fulfill({ status: 503, json: { code: 'map_unavailable' } });
        if (p === '/api/free-transports' && req.method() === 'POST') {
            state.item = { ...state.item, ...req.postDataJSON() };
            return route.fulfill({ status: 201, json: state.item });
        }
        if (p === '/api/free-transports') return route.fulfill({ json: data(state.item.active ? [state.item] : []) });
        if (p === '/api/my/free-transports') {
            const scope = url.searchParams.get('scope');
            return route.fulfill({ json: data(state.account?.id === state.item.driver.id && (!scope || (scope === 'active' ? state.item.active : !state.item.active)) ? [state.item] : []) });
        }
        if (p === `/api/free-transports/${id}/requests` || p === '/api/my/free-transport-requests') return route.fulfill({ json: data([]) });
        if (p === `/api/free-transports/${id}`) return route.fulfill({ json: state.item });
        if (p === `/api/free-transports/${id}/withdraw`) {
            state.item = { ...state.item, active: false, status: 'WITHDRAWN' };
            return route.fulfill({ json: state.item });
        }
        if (['/api/trips', '/api/cargo-requests', '/api/parcel-orders', '/api/ride-requests', '/api/directions/popular', '/api/my/trips', '/api/my/cargo-requests', '/api/my/parcel-orders', '/api/my/ride-requests', '/api/my/passenger-requests', '/api/my/parcel-requests', '/api/my/cargo-offers', '/api/my/ride-offers', '/api/my/parcel-offers'].includes(p)) return route.fulfill({ json: data([]) });
        if (/^\/api\/(cargo-requests|parcel-orders|ride-requests)\/[^/]+\/offers$/.test(p) && req.method() === 'GET') return route.fulfill({ json: data([]) });
        state.unknown.push(`${req.method()} ${p}`);
        return route.fulfill({ status: 404, json: { code: 'not_found' } });
    });
    t.after(async () => {
        await page.close();
        assert.deepEqual(state.errors, []);
        assert.deepEqual(state.unknown, []);
    });
    await page.goto(base + url);
    await expect(page.locator('body')).toHaveClass(/is-ready/);
    return { page, state };
}

async function choose(page, selector, label) {
    await page.locator(selector).fill(label);
    const field = page.locator(selector).locator('xpath=ancestor::*[contains(concat(" ",normalize-space(@class)," ")," sg-field ")][1]');
    await field.locator('.sg-place-search > button').click();
    await field.locator('.sg-place-choice').click();
}
async function fillForm(page, mode = 'ROUTE') {
    await page.locator('#free-mode').selectOption(mode);
    if (mode === 'AREA') await choose(page, '#free-area', from.label);
    else {
        await choose(page, '#free-from', from.label);
        await choose(page, '#free-to', to.label);
    }
    await page.locator('#free-start').fill('2099-10-21T10:00');
    await page.locator('#free-end').fill('2099-10-21T18:00');
    await page.locator('#free-conditions').fill(item.conditions);
    await page.locator('#free-price').fill('1500');
}
async function openMy(page) {
    await page.locator('[data-role-choice="driver"]:visible').first().click();
    await page.locator('[data-nav="my"]:visible').first().click();
    await page.locator('[data-my-tab="publications"]').click();
}

async function selectLanguage(page, language) {
    const direct = page.locator(`[data-language="${language}"]:visible`).first();
    if (await direct.count()) return direct.click();
    await page.locator('.sg-header__menu').click();
    await page.locator(`#sg-offcanvas [data-language="${language}"]`).click();
    await page.locator('#sg-offcanvas [data-menu-close]').click();
}

async function noOverflow(page) {
    const sizes = await page.evaluate(() => ({ width: document.documentElement.scrollWidth, viewport: document.documentElement.clientWidth }));
    assert.ok(sizes.width <= sizes.viewport + 1, JSON.stringify(sizes));
}
const submit = page => page.locator('#free-transport-form [type="submit"]').click();

for (const language of ['ru', 'ky']) for (const width of [1280, 360]) {
    test(`Маршрут: публикация, поиск, мои, снятие; ${language}, ${width}px`, async t => {
        const { page, state } = await open(t, '/', { width, account: { language } });
        await page.locator('#home-driver-actions a[href="/create.html?type=free-transport"]').click();
        await fillForm(page);
        await page.locator('#free-transport-form .create-map-disclosure > summary').click();
        await expect(page.locator('#free-transport-map .map-info')).toContainText(/недоступен|жеткиликсиз/);
        await noOverflow(page);
        await submit(page);
        await expect(page.locator('.details-layout')).toBeVisible();
        assert.equal(state.item.availableFrom, item.availableFrom);
        assert.equal(state.item.area, null);
        await expect(page.locator('.details-comment')).toHaveText(item.conditions);
        await expect(page.locator('#details-root')).not.toContainText(account.phone);
        await expect(page.locator('#details-root')).not.toContainText(account.vehicle.licensePlate);
        await noOverflow(page);
        await page.goto(base + '/?mode=freeTransport');
        await expect(page.locator('#results .feed-card')).toHaveCount(1);
        await choose(page, '#search-from', from.label);
        await page.locator('#search-vehicle').selectOption('PORTER');
        await page.locator('#search-submit').click();
        await expect.poll(() => state.requests.some(r => r.path === '/api/free-transports' && r.query.fromLocalityKey === from.localityKey && r.query.vehicleType === 'PORTER')).toBe(true);
        await page.reload();
        await expect(page.locator('#search-from')).toHaveValue(from.label);
        await expect(page.locator('#search-vehicle')).toHaveValue('PORTER');
        await noOverflow(page);
        await openMy(page);
        await expect(page.locator('#my-list a[href*="type=free-transport"]')).toHaveCount(1);
        await page.locator('#my-list a[href*="type=free-transport"]').click();
        await page.locator('[data-i18n="freeTransport.withdraw"]').click();
        await page.locator('.uk-modal.uk-open .uk-button-primary').click();
        await expect(page.locator('[data-i18n="status.freeTransport.WITHDRAWN"]')).toBeVisible();
        await expect(page.locator('[data-i18n="freeTransport.withdraw"]')).toHaveCount(0);
        await page.goto(base + '/?mode=freeTransport');
        await expect(page.locator('#results .sg-state--empty')).toBeVisible();
        await openMy(page);
        await expect(page.locator('#my-list a[href*="type=free-transport"]')).toHaveCount(0);
        await page.locator('[data-my-scope="history"]').click();
        await expect(page.locator('#my-list [data-i18n="status.freeTransport.WITHDRAWN"]')).toBeVisible();
        await noOverflow(page);
    });
}

test('Район, договорная цена и поиск после перезагрузки', async t => {
    const { page, state } = await open(t, '/create.html?type=free-transport', { width: 360, account: { language: 'ky' } });
    await fillForm(page, 'AREA');
    await page.locator('#free-price-unit').selectOption('NEGOTIABLE');
    await expect(page.locator('#free-price')).toBeHidden();
    await expect(page.locator('#free-from')).toBeHidden();
    await page.locator('#free-transport-form .create-map-disclosure > summary').click();
    await expect(page.locator('#free-transport-map .leaflet-overlay-pane path')).toHaveCount(1);
    await submit(page);
    await expect(page.locator('.details-layout')).toBeVisible();
    assert.equal(state.item.price, null);
    assert.equal(state.item.from, null);
    assert.deepEqual(state.item.area, from);
    assert.equal(state.requests.filter(r => r.path === '/api/maps/route').length, 0);
    await page.goto(base + '/?mode=freeTransport');
    await page.locator('#search-free-mode').selectOption('AREA');
    await choose(page, '#search-free-area', from.label);
    await page.locator('#search-date').fill('2099-10-21');
    await page.locator('#search-submit').click();
    await expect.poll(() => state.requests.some(r => r.query.mode === 'AREA' && r.query.areaLocalityKey === from.localityKey && !r.query.fromLocalityKey)).toBe(true);
    await page.reload();
    await expect(page.locator('#search-free-mode')).toHaveValue('AREA');
    await expect(page.locator('#search-free-area')).toHaveValue(from.label);
    await expect(page.locator('#search-from')).toBeHidden();
    await page.locator('[data-mode="passenger"]').click();
    await expect(page.locator('#search-from')).toBeVisible();
    await expect(page.locator('#search-free-area')).toBeHidden();
    await expect(page.locator('#results .sg-state--empty')).toBeVisible();
    await noOverflow(page);
});

test('Телефон, ошибки полей и смена языка сохраняют черновик', async t => {
    const { page, state } = await open(t, '/create.html?type=free-transport', { account: { phone: null } });
    await fillForm(page);
    await page.locator('#free-end').fill('2099-10-21T09:00');
    await submit(page);
    await expect(page.locator('#free-end')).toHaveAttribute('aria-invalid', 'true');
    await expect(page.locator('#free-phone')).toHaveAttribute('aria-invalid', 'true');
    await selectLanguage(page, 'ky');
    await expect(page.locator('html')).toHaveAttribute('lang', 'ky');
    await expect(page.locator('#free-conditions')).toHaveValue(item.conditions);
    await expect(page.locator('#free-from')).toHaveValue(from.label);
    await page.locator('#free-mode').selectOption('AREA');
    await page.locator('#free-mode').selectOption('ROUTE');
    await expect(page.locator('#free-from')).toHaveValue(from.label);
    await page.locator('#free-end').fill('2099-10-21T18:00');
    await page.locator('#free-phone').fill('+996700123456');
    await submit(page);
    await expect(page.locator('.details-layout')).toBeVisible();
    assert.deepEqual(state.requests.filter(r => ['/api/account/phone', '/api/free-transports'].includes(r.path) && r.method !== 'GET').map(r => r.path), ['/api/account/phone', '/api/free-transports']);
});

for (const [name, options, guard] of [['гость', { guest: true }, 'login'], ['без машины', { account: { vehicle: null } }, 'vehicle']]) {
    test(`Форма: ${name}`, async t => {
        const { page } = await open(t, '/create.html?type=free-transport', options);
        await expect(page.locator('#free-transport-form')).toBeHidden();
        const href = new URL(await page.locator('#create-guard a').getAttribute('href'), base);
        assert.equal(href.pathname, guard === 'login' ? '/login.html' : '/profile.html');
        if (guard === 'vehicle') assert.equal(href.hash, '#vehicle');
        assert.equal(href.searchParams.get('next'), '/create.html?type=free-transport');
    });
}

for (const [name, options] of [['гость', { guest: true }], ['другой водитель', { account: { id: 'other' } }], ['истёкший период', { item: { active: false } }]]) {
    test(`Снять объявление нельзя: ${name}`, async t => {
        const { page } = await open(t, `/details.html?type=free-transport&id=${id}`, options);
        await expect(page.locator('.details-layout')).toBeVisible();
        await expect(page.locator('[data-i18n="freeTransport.withdraw"]')).toHaveCount(0);
        if (options.item) await expect(page.locator('[data-i18n="status.freeTransport.EXPIRED"]')).toBeVisible();
    });
}

test('Ошибка публикации сохраняет форму и допускает повтор', async t => {
    let fail = true;
    const { page } = await open(t, '/create.html?type=free-transport', { routes: {
        '/api/free-transports': (route, state) => {
            if (fail) return route.fulfill({ status: 500, json: { code: 'internal_error' } });
            state.item = { ...state.item, ...route.request().postDataJSON() };
            return route.fulfill({ status: 201, json: state.item });
        }
    } });
    await fillForm(page);
    await submit(page);
    await expect(page.locator('#free-transport-form .sg-form-alert')).toBeVisible();
    await expect(page.locator('#free-conditions')).toHaveValue(item.conditions);
    await expect(page.locator('#free-transport-form [type="submit"]')).toBeEnabled();
    fail = false;
    await submit(page);
    await expect(page.locator('.details-layout')).toBeVisible();
});

test('Истечение периода при снятии обновляет статус и действия', async t => {
    const { page } = await open(t, `/details.html?type=free-transport&id=${id}`, { routes: {
        [`/api/free-transports/${id}/withdraw`]: (route, state) => {
            state.item.active = false;
            return route.fulfill({ status: 409, json: { code: 'publication_closed' } });
        }
    } });
    await page.locator('[data-i18n="freeTransport.withdraw"]').click();
    await page.locator('.uk-modal.uk-open .uk-button-primary').click();
    await expect(page.locator('[data-i18n="status.freeTransport.EXPIRED"]')).toBeVisible();
    await expect(page.locator('[data-i18n="freeTransport.withdraw"]')).toHaveCount(0);
});

const client = { id: 'client', name: 'Клиент' };
const transportRequest = { id: 'request', freeTransportId: id, client, date: '2099-10-21', description: 'Стол и два стула', comment: 'Второй этаж', status: 'PENDING', createdAt: item.createdAt };
for (const language of ['ru', 'ky']) {
    test(`Запрос клиента: ошибка, повтор, отмена; ${language}, 360px`, async t => {
        let saved = null, attempts = 0;
        const { page, state } = await open(t, `/details.html?type=free-transport&id=${id}`, {
            width: 360, account: { ...client, language, roles: ['CLIENT'], vehicle: null },
            routes: {
                '/api/my/free-transport-requests': route => route.fulfill({ json: data(saved ? [saved] : []) }),
                [`/api/free-transports/${id}/requests`]: route => {
                    if (++attempts === 1) return route.fulfill({ status: 503, json: { code: 'internal_error' } });
                    saved = { ...transportRequest, ...route.request().postDataJSON() };
                    return route.fulfill({ status: 201, json: saved });
                },
                '/api/free-transport-requests/request/cancel': route => {
                    saved.status = 'CANCELLED';
                    return route.fulfill({ json: saved });
                }
            }
        });
        await page.locator('#free-request-date').fill(transportRequest.date);
        await page.locator('#free-request-description').fill(transportRequest.description);
        await page.locator('#free-request-comment').fill(transportRequest.comment);
        const submitRequest = page.locator('.free-transport-request-form [type="submit"]');
        await submitRequest.click();
        await expect(page.locator('.free-transport-request-form .sg-alert')).toBeVisible();
        await expect(page.locator('#free-request-description')).toHaveValue(transportRequest.description);
        await submitRequest.click();
        await expect(page.locator('[data-i18n="status.freeTransportRequest.PENDING"]')).toBeVisible();
        await expect(page.locator('.free-transport-request-form')).toHaveCount(0);
        await expect(page.locator('[data-i18n="freeTransport.requests.accept"]')).toHaveCount(0);
        await expect(page.locator('[data-i18n="details.contacts.show"]')).toHaveCount(0);
        assert.equal(state.requests.filter(r => r.path.endsWith('/requests') && r.method === 'POST').length, 2);
        await noOverflow(page);
        await page.locator('[data-i18n="freeTransport.requests.cancel"]').click();
        await page.locator('.uk-modal.uk-open .uk-button-primary').click();
        await expect(page.locator('[data-i18n="status.freeTransportRequest.CANCELLED"]')).toBeVisible();
        await expect(page.locator('.free-transport-request-form')).toBeVisible();
    });
}

test('Водитель принимает и завершает заказ, объявление уходит из поиска', async t => {
    const request = { ...transportRequest };
    const { page } = await open(t, '/?view=search&mode=freeTransport', { routes: {
        [`/api/free-transports/${id}/requests`]: route => route.fulfill({ json: data([request]) }),
        '/api/free-transport-requests/request/accept': (route, state) => {
            request.status = 'ACCEPTED';
            state.item.status = 'BOOKED';
            state.item.active = false;
            return route.fulfill({ json: request });
        },
        '/api/free-transport-requests/request/complete': (route, state) => {
            request.status = 'COMPLETED';
            state.item.status = 'COMPLETED';
            return route.fulfill({ json: request });
        }
    } });
    await expect(page.locator('#results .feed-card')).toHaveCount(1);
    await page.locator('#results a').click();
    await page.locator('[data-i18n="freeTransport.requests.accept"]').click();
    await page.locator('.uk-modal.uk-open .uk-button-primary').click();
    await expect(page.locator('[data-i18n="status.freeTransportRequest.ACCEPTED"]')).toBeVisible();
    await expect(page.locator('[data-i18n="freeTransport.requests.accept"]')).toHaveCount(0);
    await page.goto(base + '/?view=search&mode=freeTransport');
    await expect(page.locator('#results .sg-state--empty')).toBeVisible();
    await page.goto(base + `/details.html?type=free-transport&id=${id}`);
    await page.locator('[data-i18n="freeTransport.requests.complete"]').click();
    await page.locator('.uk-modal.uk-open .uk-button-primary').click();
    await expect(page.locator('[data-i18n="status.freeTransportRequest.COMPLETED"]')).toBeVisible();
    await expect(page.locator('[data-i18n="status.freeTransport.COMPLETED"]')).toBeVisible();
});

for (const language of ['ru', 'ky']) {
    test(`Мобильное меню открывает свободный транспорт; ${language}`, async t => {
        const { page } = await open(t, '/', { width: 360, account: { language } });
        await page.locator('.sg-bottom-nav [data-nav="create"]').click();
        const link = page.locator('#create-chooser [data-i18n="create.choose.free-transport"]');
        await expect(link).toBeVisible();
        await expect(link).toContainText(language === 'ru' ? 'Свободный транспорт' : 'Бош транспорт');
        await link.click();
        await expect(page.locator('#free-transport-form')).toBeVisible();
        await noOverflow(page);
    });
}

test('Мобильный поиск района сохраняет фильтр после обновления', async t => {
    const { page } = await open(t, '/?view=search&mode=freeTransport', { width: 360 });
    await page.locator('#search-free-mode').selectOption('AREA');
    await expect(page.locator('#search-from')).toBeHidden();
    await choose(page, '#search-free-area', from.label);
    await page.locator('#search-submit').click();
    await page.reload();
    await expect(page.locator('#search-free-area')).toHaveValue(from.label);
    await expect(page.locator('#search-from')).toBeHidden();
});

test('В «Моих» клиентские запросы отделены от водительских предложений', async t => {
    const trip = { id: 'trip', from, to, driver: { id: 'other', name: 'Другой водитель' }, departureAt: item.availableFrom, pricePerPassenger: '500' };
    const cargo = { id: 'cargo', from, to, departureAt: item.availableFrom, cargoType: 'Мебель', client };
    const ride = { id: 'ride', from, to, departureAt: item.availableFrom, passenger: client };
    const parcel = { id: 'parcel', from, to, date: transportRequest.date, description: 'Коробка' };
    const pending = { status: 'PENDING', price: '500', createdAt: item.createdAt };
    const { page } = await open(t, '/?view=my', { width: 360, role: 'client', item: { driver: { id: 'other', name: 'Другой водитель' } }, routes: {
        '/api/my/passenger-requests': route => route.fulfill({ json: data([{ ...pending, id: 'passenger', tripId: trip.id }]) }),
        '/api/my/parcel-requests': route => route.fulfill({ json: data([{ ...pending, id: 'parcel-request', tripId: trip.id, status: 'WAITING_PRICE', description: 'Посылка в поездке' }]) }),
        '/api/my/cargo-offers': route => route.fulfill({ json: data([{ ...pending, id: 'cargo-offer', cargoRequestId: cargo.id }]) }),
        '/api/my/ride-offers': route => route.fulfill({ json: data([{ ...pending, id: 'ride-offer', rideRequestId: ride.id }]) }),
        '/api/my/parcel-offers': route => route.fulfill({ json: data([{ ...pending, id: 'parcel-offer', parcelOrderId: parcel.id }]) }),
        '/api/my/free-transport-requests': route => route.fulfill({ json: data([{ ...transportRequest, client: driver }]) }),
        '/api/trips/trip': route => route.fulfill({ json: trip }),
        '/api/cargo-requests/cargo': route => route.fulfill({ json: cargo }),
        '/api/ride-requests/ride': route => route.fulfill({ json: ride }),
        '/api/parcel-orders/parcel': route => route.fulfill({ json: parcel })
    } });
    await page.locator('[data-my-tab="requests"]').click();
    await expect(page.locator('#my-list .order-card')).toHaveCount(3);
    for (const kind of ['trip', 'parcel', 'free-transport']) {
        await expect(page.locator(`#my-list [data-i18n="orders.types.${kind}"]`)).toBeVisible();
    }
    await expect(page.locator('#my-list')).toContainText(transportRequest.description);
    await noOverflow(page);
    await page.locator('[data-role-choice="driver"]:visible').first().click();
    await expect(page.locator('#my-list .order-card')).toHaveCount(3);
    for (const kind of ['cargo', 'ride', 'parcel']) {
        await expect(page.locator(`#my-list [data-order-id="${kind}-offer:${kind}-offer"]`)).toBeVisible();
    }
    await expect(page.locator('#my-list a[href*="type=free-transport"]')).toHaveCount(0);
    await noOverflow(page);
    await page.locator('[data-role-choice="client"]:visible').first().click();
    await expect(page.locator('#my-list .order-card')).toHaveCount(3);
});

for (const language of ['ru', 'ky']) {
    test(`Из мобильного меню можно выйти из аккаунта; ${language}`, async t => {
        const { page, state } = await open(t, '/', {
            width: 360, account: { language }, routes: {
                '/api/auth/logout': (route, current) => {
                    current.account = null;
                    return route.fulfill({ status: 204 });
                }
            }
        });
        await expect(page.locator('.sg-account__toggle')).toBeHidden();
        await page.locator('.sg-header__menu').click();
        await page.locator('#sg-offcanvas [data-i18n="nav.logout"]').click();
        await expect(page.locator('#home-orders a[href*="login.html"]')).toBeVisible();
        await expect(page.locator('[data-role-choice]')).toHaveCount(0);
        assert.equal(state.requests.filter(request => request.path === '/api/auth/logout').length, 1);
    });
}

test('Сброс очищает фильтры; главная открывается отдельно', async t => {
    const { page, state } = await open(t, '/?view=search&mode=freeTransport&vehicleType=PORTER');
    await expect(page.locator('#results .feed-card')).toHaveCount(1);
    await page.locator('#search-reset').click();
    await expect(page.locator('#search-vehicle')).toHaveValue('');
    await expect(page).toHaveURL(/view=search/);
    await expect(page.locator('#results .feed-card')).toHaveCount(1);
    await page.locator('[data-nav="home"]:visible').first().click();
    await expect(page).toHaveURL(base + '/');
    await expect(page.locator('#home-discover .sg-state--empty')).toBeVisible();
    await expect(page.locator('#home-directions .sg-state--empty')).toBeVisible();
    assert.ok(state.requests.some(request => request.path === '/api/trips' && request.query.size === '2'));
});

test('Посылки и пассажирские заявки разделены на активные и историю', async t => {
    const states = [
        { name: 'open', status: 'OPEN', active: true },
        { name: 'selected', status: 'DRIVER_SELECTED', active: false },
        { name: 'completed', status: 'COMPLETED', active: false },
        { name: 'cancelled', status: 'CANCELLED', active: false },
        { name: 'expired', status: 'OPEN', active: false }
    ];
    const publications = kind => states.map(state => ({
        ...state, id: `${kind}-${state.name}`, from, to, createdAt: item.createdAt,
        date: state.name === 'expired' ? '2020-01-01' : '2099-10-21',
        departureAt: state.name === 'expired' ? '2020-01-01T10:00:00+06:00' : item.availableFrom,
        budget: '300', desiredPrice: '500', category: 'Коробка'
    }));
    const { page } = await open(t, '/?view=my&section=publications', { width: 360, role: 'client', routes: {
        '/api/my/free-transports': route => route.fulfill({ json: data([]) }),
        '/api/my/parcel-orders': route => route.fulfill({ json: data(publications('parcel')) }),
        '/api/my/ride-requests': route => route.fulfill({ json: data(publications('ride')) })
    } });
    async function checkScope(scope) {
        const active = scope === 'active';
        await expect(page.locator('#my-list .order-card')).toHaveCount(active ? 4 : 6);
        for (const kind of ['parcel', 'ride']) for (const state of states) {
            const belongsToActive = state.name === 'open' || state.name === 'selected';
            await expect(page.locator(`#my-list a[href="/details.html?type=${kind}&id=${kind}-${state.name}&from=my"]`))
                .toHaveCount(belongsToActive === active ? 1 : 0);
        }
        await noOverflow(page);
    }
    await checkScope('active');
    await page.locator('[data-my-scope="history"]').click();
    await checkScope('history');
    await page.locator('[data-my-scope="active"]').click();
    await checkScope('active');
});

test('Переход по ссылке между активными и историей сохраняет выбранный раздел', async t => {
    const { page } = await open(t, '/?view=my&section=publications', { item: { active: false, status: 'WITHDRAWN' } });
    await expect(page.locator('[data-my-scope="active"]')).toHaveAttribute('aria-selected', 'true');
    await expect(page.locator('#my-list .order-card')).toHaveCount(0);
    await page.goto(base + '/?view=my&section=publications&scope=history');
    await expect(page).toHaveURL(base + '/?view=my&section=publications&scope=history');
    await expect(page.locator('[data-my-scope="history"]')).toHaveAttribute('aria-selected', 'true');
    await expect(page.locator('#my-list .order-card')).toHaveCount(1);
    await page.goto(base + '/?view=my&section=publications');
    await expect(page.locator('[data-my-scope="active"]')).toHaveAttribute('aria-selected', 'true');
    await expect(page.locator('#my-list .order-card')).toHaveCount(0);
    await page.goBack();
    await expect(page.locator('[data-my-scope="history"]')).toHaveAttribute('aria-selected', 'true');
    await expect(page.locator('#my-list .order-card')).toHaveCount(1);
    await page.goForward();
    await expect(page.locator('[data-my-scope="active"]')).toHaveAttribute('aria-selected', 'true');
    await expect(page.locator('#my-list .order-card')).toHaveCount(0);
});

test('Мобильный поиск показывает фильтры выбранного режима', async t => {
    const { page } = await open(t, '/', { width: 360, role: 'client' });
    await expect(page.locator('html')).toHaveAttribute('data-layout', 'mobile');
    await expect(page.locator('#search-page')).toBeHidden();
    await page.locator('.sg-bottom-nav [data-nav="search"]').click();
    await expect(page.locator('#search-min-seats')).toBeVisible();
    await expect(page.locator('#search-max-price')).toBeVisible();
    await expect(page.locator('#search-vehicle')).toBeVisible();
    await page.locator('#search-min-seats').fill('2');
    await page.locator('#search-max-price').fill('500');
    await page.locator('#search-vehicle').selectOption('CAR');
    await noOverflow(page);
    await page.locator('[data-mode="freeTransport"]').click();
    await expect(page.locator('#search-min-seats')).toBeHidden();
    await expect(page.locator('#search-max-price')).toBeHidden();
    await page.locator('#search-vehicle').selectOption('PORTER');
    await expect(page.locator('[data-mode="cargo"]')).toBeHidden();
    await page.locator('[data-role-choice="driver"]:visible').first().click();
    await page.locator('[data-mode="cargo"]').click();
    await expect(page.locator('#search-vehicle')).toBeVisible();
    await noOverflow(page);
    await page.locator('[data-mode="parcelOrders"]').click();
    await expect(page.locator('#search-min-seats')).toBeHidden();
    await expect(page.locator('#search-max-price')).toBeHidden();
    await expect(page.locator('#search-vehicle')).toBeHidden();
});
