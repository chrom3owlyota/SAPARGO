const { createServer } = require('node:http');
const fs = require('node:fs/promises');
const path = require('node:path');
const assert = require('node:assert/strict');
const { test, before, after } = require('node:test');
const { chromium, expect } = require('@playwright/test');

const root = path.resolve(__dirname, '../../src/main/resources/static');
const id = '11111111-1111-4111-8111-111111111111';
const date = new Date(Date.now() + 3 * 86400000).toISOString().slice(0, 10);
const sender = { id: 'sender', name: 'Отправитель', email: 'sender@example.test', phone: '+996700123456', language: 'ru', roles: ['CLIENT'], vehicle: null };
const carrier = { id: 'driver-search', name: 'Перевозчик', email: 'driver@example.test', phone: '+996700000099', language: 'ru', roles: ['CLIENT', 'DRIVER'], vehicle: { type: 'CAR', brand: 'Toyota', model: 'Camry', color: 'Белый', passengerCapacity: 4, licensePlate: '01 KG 123 ABC' } };
const from = { label: 'Бишкек', localityName: 'Бишкек', localityKey: 'kg:bishkek', latitude: 42.8746, longitude: 74.5698 };
const to = { label: 'Каракол', localityName: 'Каракол', localityKey: 'kg:karakol', latitude: 42.4907, longitude: 78.3936 };
const order = {
    id, sender: { id: sender.id, name: sender.name }, from, to, date,
    category: 'CLOTHES', description: 'Коробка с одеждой', weightKg: '3.000', dimensions: '40 × 30 × 20 см',
    budget: '300.00', status: 'OPEN', active: true, createdAt: '2026-10-15T20:00:00+06:00', updatedAt: '2026-10-15T20:00:00+06:00'
};
const data = (items, page = 0, size = 9, totalElements = items.length) => ({ items, page, size, totalElements });
let browser;
let base;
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
    const page = await browser.newPage({ viewport: options.viewport || { width: 1280, height: 800 }, timezoneId: options.timezone || 'Asia/Bishkek' });
    page.setDefaultTimeout(6000);
    const state = {
        account: options.guest ? null : { ...sender, ...options.account },
        order: { ...order, ...options.order },
        offers: [...(options.offers || [])],
        offerFailed: false,
        requests: [], errors: [], unknown: []
    };
    if (state.account?.vehicle) {
        await page.addInitScript(({ id, role }) => {
            const key = `sapargo.role.${id}`;
            if (!localStorage.getItem(key)) localStorage.setItem(key, role);
        }, { id: state.account.id, role: options.role || 'driver' });
    }
    page.on('pageerror', error => state.errors.push(error.message));
    await page.route('https://**', route => route.abort());
    await page.route('**/api/**', async route => {
        const req = route.request();
        const url = new URL(req.url());
        const p = url.pathname;
        state.requests.push({ path: p, method: req.method(), query: Object.fromEntries(url.searchParams), body: req.postData() ? req.postDataJSON() : null });
        if (options.routes?.[p]) return options.routes[p](route, state);
        if (p === '/api/account') return route.fulfill(state.account ? { json: state.account } : { status: 401, json: { code: 'authentication_required' } });
        if (p === '/api/csrf') return route.fulfill({ json: { headerName: 'X-CSRF-TOKEN', token: 'parcel-ui-test' } });
        if (p === '/api/account/language') {
            state.account.language = req.postDataJSON().language;
            return route.fulfill({ json: state.account });
        }
        if (p === '/api/account/phone') {
            state.account.phone = req.postDataJSON().phone;
            return route.fulfill({ json: state.account });
        }
        if (p === '/api/maps/places') return route.fulfill({ json: { items: [url.searchParams.get('q').includes('Каракол') ? to : from] } });
        if (p === '/api/maps/route') return route.fulfill({ status: 503, json: { code: 'map_unavailable' } });
        if (p === '/api/reviews/ratings') return route.fulfill({ json: [] });
        if (p === '/api/parcel-orders' && req.method() === 'POST') {
            state.order = { ...state.order, ...req.postDataJSON() };
            return route.fulfill({ status: 201, json: state.order });
        }
        if (p === '/api/parcel-orders') return route.fulfill({ json: data(state.order.active ? [state.order] : []) });
        if (p === '/api/my/parcel-orders') return route.fulfill({ json: data(state.account?.id === state.order.sender.id ? [state.order] : []) });
        if (p === `/api/parcel-orders/${id}`) return route.fulfill({ json: state.order });
        if (p === `/api/parcel-orders/${id}/offers`) {
            if (req.method() === 'POST') {
                if (options.failOfferOnce && !state.offerFailed) {
                    state.offerFailed = true;
                    return route.fulfill({ status: 409, json: { code: 'duplicate_offer' } });
                }
                const body = req.postDataJSON();
                const created = {
                    id: `parcel-offer-${state.offers.length + 1}`, parcelOrderId: id,
                    driver: { id: state.account.id, name: state.account.name },
                    vehicle: state.account.vehicle,
                    price: body.price, pickupAt: body.pickupAt, comment: body.comment,
                    status: 'PENDING', createdAt: new Date().toISOString(), updatedAt: new Date().toISOString()
                };
                state.offers.push(created);
                return route.fulfill({ status: 201, json: created });
            }
            return route.fulfill({ json: data(state.offers, Number(url.searchParams.get('page') || 0), Number(url.searchParams.get('size') || 20), state.offers.length) });
        }
        if (p === '/api/my/parcel-offers') {
            const mine = state.offers.filter(offer => offer.driver.id === state.account?.id);
            return route.fulfill({ json: data(mine, Number(url.searchParams.get('page') || 0), Number(url.searchParams.get('size') || 20), mine.length) });
        }
        const offerAction = p.match(/^\/api\/parcel-offers\/([^/]+)\/(accept|withdraw|contacts)$/);
        if (offerAction) {
            const [, offerId, action] = offerAction;
            const offer = state.offers.find(item => item.id === offerId);
            if (!offer) return route.fulfill({ status: 404, json: { code: 'not_found' } });
            if (action === 'accept' && req.method() === 'POST') {
                state.order = { ...state.order, status: 'DRIVER_SELECTED', active: false };
                offer.status = 'ACCEPTED';
                state.offers.filter(item => item.id !== offerId && item.status === 'PENDING')
                    .forEach(item => { item.status = 'NOT_SELECTED'; });
                return route.fulfill({ json: offer });
            }
            if (action === 'withdraw' && req.method() === 'POST') {
                offer.status = 'WITHDRAWN';
                return route.fulfill({ json: offer });
            }
            if (action === 'contacts' && req.method() === 'GET') {
                if (offer.status !== 'ACCEPTED') return route.fulfill({ status: 409, json: { code: 'contacts_unavailable' } });
                return route.fulfill({ json: {
                        client: { id: state.order.sender.id, name: state.order.sender.name, phone: sender.phone },
                        driver: { id: offer.driver.id, name: offer.driver.name, phone: '+996700000099' },
                        licensePlate: offer.vehicle?.licensePlate || '01 KG 123 ABC'
                    } });
            }
        }
        if (p === `/api/parcel-orders/${id}/complete` && req.method() === 'POST') {
            state.order = { ...state.order, status: 'COMPLETED', active: false };
            return route.fulfill({ json: state.offers.find(offer => offer.status === 'ACCEPTED') });
        }
        if (p === `/api/parcel-orders/${id}/cancel`) {
            state.order = { ...state.order, status: 'CANCELLED', active: false };
            state.offers.filter(offer => offer.status === 'PENDING').forEach(offer => { offer.status = 'NOT_SELECTED'; });
            return route.fulfill({ json: state.order });
        }
        if (['/api/free-transports', '/api/trips', '/api/cargo-requests', '/api/my/trips', '/api/my/cargo-requests', '/api/my/ride-requests', '/api/my/free-transports', '/api/directions/popular', '/api/ride-requests', '/api/my/passenger-requests', '/api/my/parcel-requests', '/api/my/cargo-offers', '/api/my/ride-offers', '/api/my/free-transport-requests'].includes(p)) return route.fulfill({ json: data([]) });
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

async function openMy(page) {
    await page.locator('[data-nav="my"]:visible').first().click();
    await page.locator('[data-my-tab="publications"]').click();
}

async function fillParcel(page) {
    await choose(page, '#parcel-from', from.label);
    await choose(page, '#parcel-to', to.label);
    await page.locator('#parcel-category').selectOption('CLOTHES');
    await page.locator('#parcel-description').fill(order.description);
    await page.locator('#parcel-weight').fill('3');
    await page.locator('#parcel-dimensions').fill(order.dimensions);
    await page.locator('#parcel-date').fill(date);
    await page.locator('#parcel-budget').fill('300');
}

function offerFixture(idValue, driverId, driverName, status = 'PENDING') {
    return {
        id: idValue, parcelOrderId: id,
        driver: { id: driverId, name: driverName },
        vehicle: { type: 'CAR', brand: 'Toyota', model: 'Camry', licensePlate: '01 KG 123 ABC' },
        price: '350.00', pickupAt: `${date}T10:00:00+06:00`, comment: 'Заберу у подъезда', status,
        createdAt: '2026-10-15T20:00:00+06:00', updatedAt: '2026-10-15T20:00:00+06:00'
    };
}

async function noOverflow(page) {
    const { width, viewport } = await page.evaluate(() => ({ width: document.documentElement.scrollWidth, viewport: document.documentElement.clientWidth }));
    assert.ok(width <= viewport + 1, `Horizontal overflow: ${width} > ${viewport}`);
}

for (const language of ['ru', 'ky']) {
    for (const width of [1280, 360]) {
        test(`Публикация, подробности и мои посылки: ${language}, ${width}px`, async t => {
            const { page, state } = await open(t, '/', { account: { language }, viewport: { width, height: 800 } });
            await noOverflow(page);
            await page.locator('[data-nav="create"]:visible').first().click();
            await page.locator('#create-chooser [data-i18n="create.choose.parcel"]').click();
            await expect(page.locator('#parcel-form')).toBeVisible();
            await fillParcel(page);
            await page.locator('#parcel-form .create-map-disclosure > summary').click();
            await expect(page.locator('#parcel-map .map-info')).toContainText(/недоступен|жеткиликсиз/);
            await noOverflow(page);
            await page.evaluate(() => window.scrollTo(0, 0));
            await page.screenshot({ path: path.join(__dirname, `../test-results/parcel-form-${language}-${width}.png`), fullPage: true });
            await page.locator('#parcel-form [type="submit"]').click();
            await expect(page.locator('.details-layout')).toBeVisible();
            assert.deepEqual(state.requests.find(r => r.path === '/api/parcel-orders' && r.method === 'POST').body, {
                from, to, category: 'CLOTHES', description: order.description, weightKg: '3', dimensions: order.dimensions, date, budget: '300'
            });
            await expect(page.locator('.details-comment')).toHaveText(order.description);
            await expect(page.locator('[data-i18n="details.parcelOrder.cancel"]')).toBeVisible();
            await noOverflow(page);
            await page.screenshot({ path: path.join(__dirname, `../test-results/parcel-details-${language}-${width}.png`), fullPage: true });
            await openMy(page);
            await expect(page.locator('#my-list a[href*="type=parcel"]')).toHaveCount(1);
            await noOverflow(page);
            const dictionary = JSON.parse(await fs.readFile(path.join(root, `i18n/${language === 'ky' ? 'kg' : 'ru'}.json`), 'utf8'));
            await expect(page.locator('#my-list [data-i18n="status.parcelOrder.OPEN"]')).toHaveText(dictionary.status.parcelOrder.OPEN);
        });
    }
}

test('Гость проходит через вход с возвратом к форме посылки', async t => {
    const { page } = await open(t, '/', { guest: true });
    await page.locator('[data-nav="create"]:visible').first().click();
            await page.locator('#create-chooser [data-i18n="create.choose.parcel"]').click();
    await expect(page).toHaveURL(/create\.html\?type=parcel/);
    await expect(page.locator('#parcel-form')).toBeHidden();
    await page.locator('#create-guard a').click();
    await expect(page).toHaveURL(/login\.html\?next=/);
    assert.equal(new URL(page.url()).searchParams.get('next'), '/create.html?type=parcel');
});

test('Ошибки полей и переключение языка сохраняют введённое; дата учитывает Бишкек', async t => {
    const { page, state } = await open(t, '/create.html?type=parcel', { timezone: 'America/Los_Angeles' });
    await fillParcel(page);
    await page.locator('#parcel-weight').fill('0');
    await page.locator('#parcel-category').selectOption('');
    await page.locator('#parcel-form [type="submit"]').click();
    await expect(page.locator('#parcel-weight')).toHaveAttribute('aria-invalid', 'true');
    await expect(page.locator('#parcel-category')).toHaveAttribute('aria-invalid', 'true');
    await page.locator('.sg-header__lang [data-language="ky"]').click();
    await expect(page.locator('html')).toHaveAttribute('lang', 'ky');
    await expect(page.locator('#parcel-description')).toHaveValue(order.description);
    await expect(page.locator('#parcel-from')).toHaveValue(from.label);
    await expect(page.locator('#parcel-category option[value="CLOTHES"]')).toHaveText('Кийим');
    await page.locator('#parcel-category').selectOption('CLOTHES');
    for (const value of ['-1', '0.0001', '1.2345', '1000000000']) {
        await page.locator('#parcel-weight').fill(value);
        await page.locator('#parcel-form [type="submit"]').click();
        await expect(page.locator('#parcel-weight')).toHaveAttribute('aria-invalid', 'true');
    }
    await page.locator('#parcel-weight').fill('0.001');
    for (const value of ['-0.01', '1.001', '10000000000']) {
        await page.locator('#parcel-budget').fill(value);
        await page.locator('#parcel-form [type="submit"]').click();
        await expect(page.locator('#parcel-budget')).toHaveAttribute('aria-invalid', 'true');
    }
    await page.locator('#parcel-budget').fill('0');
    const today = new Date(Date.now() + 6 * 3600000).toISOString().slice(0, 10);
    await expect(page.locator('#parcel-date')).toHaveAttribute('min', today);
    await page.locator('#parcel-date').fill('2020-01-01');
    await page.locator('#parcel-form [type="submit"]').click();
    await expect(page.locator('#parcel-date')).toHaveAttribute('aria-invalid', 'true');
    assert.equal(state.requests.filter(r => r.path === '/api/parcel-orders' && r.method === 'POST').length, 0);
    await page.locator('#parcel-date').fill(today);
    await page.locator('#parcel-dimensions').fill('');
    await page.locator('#parcel-form [type="submit"]').click();
    await expect(page.locator('.details-layout')).toBeVisible();
    assert.equal(state.order.dimensions, null);
    assert.equal(state.order.budget, '0');
});

test('Без телефона отправка блокируется, после сохранения телефона форма отправляется', async t => {
    const { page, state } = await open(t, '/create.html?type=parcel', { account: { phone: null } });
    await fillParcel(page);
    await page.locator('#parcel-form [type="submit"]').click();
    await expect(page.locator('#parcel-phone')).toHaveAttribute('aria-invalid', 'true');
    assert.equal(state.requests.filter(r => r.path === '/api/parcel-orders' && r.method === 'POST').length, 0);
    await page.locator('#parcel-phone').fill('+996700123456');
    await page.locator('#parcel-form [type="submit"]').click();
    await expect(page.locator('.details-layout')).toBeVisible();
    const writes = state.requests.filter(r => ['POST', 'PATCH'].includes(r.method));
    assert.deepEqual(writes.map(r => r.path), ['/api/account/phone', '/api/parcel-orders']);
});

for (const [code, statusCode, fieldErrors] of [
    ['validation_failed', 400, { description: 'required' }],
    ['phone_required', 409, {}],
    ['authentication_required', 401, {}],
    ['csrf_invalid', 403, {}],
    ['internal_error', 500, {}],
    ['network_error', 0, {}]
]) {
    test(`Сбой ${code} сохраняет форму и позволяет повторить`, async t => {
        let fail = true;
        const { page } = await open(t, '/create.html?type=parcel', { routes: {
                '/api/parcel-orders': (r, state) => {
                    if (fail) return statusCode ? r.fulfill({ status: statusCode, json: { code, fieldErrors } }) : r.abort('failed');
                    state.order = { ...state.order, ...r.request().postDataJSON() };
                    return r.fulfill({ status: 201, json: state.order });
                }
            } });
        await fillParcel(page);
        await page.locator('#parcel-form [type="submit"]').click();
        await expect(page.locator('#parcel-form .sg-form-alert')).toBeVisible();
        await expect(page.locator('#parcel-description')).toHaveValue(order.description);
        await expect(page.locator('#parcel-dimensions')).toHaveValue(order.dimensions);
        await expect(page.locator('#parcel-form [type="submit"]')).toBeEnabled();
        if (code === 'phone_required') await page.locator('#parcel-phone').fill('+996700123456');
        fail = false;
        await page.locator('#parcel-form [type="submit"]').click();
        await expect(page.locator('.details-layout')).toBeVisible();
    });
}

test('Два submit во время отправки создают один запрос', async t => {
    let release;
    const gate = new Promise(resolve => { release = resolve; });
    t.after(release);
    const { page, state } = await open(t, '/create.html?type=parcel', { routes: {
            '/api/parcel-orders': async r => { await gate; return r.fulfill({ status: 201, json: order }); }
        } });
    await fillParcel(page);
    await page.locator('#parcel-form').evaluate(form => {
        form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
        form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    });
    await expect.poll(() => state.requests.filter(r => r.path === '/api/parcel-orders' && r.method === 'POST').length).toBe(1);
    await expect(page.locator('#parcel-form [type="submit"]')).toBeDisabled();
    release();
    await expect(page.locator('.details-layout')).toBeVisible();
    assert.equal(state.requests.filter(r => r.path === '/api/parcel-orders' && r.method === 'POST').length, 1);
});

for (const [name, options, canCancel] of [
    ['чужая', { account: { id: 'other', phone: '+996700000002' } }, false],
    ['гость', { guest: true }, false],
    ['прошедшая', { order: { date: '2020-01-01', active: false } }, false],
    ['отменённая', { order: { status: 'CANCELLED', active: false } }, false],
    ['своя открытая', {}, true]
]) {
    test(`Подробности: ${name}`, async t => {
        const { page } = await open(t, `/details.html?type=parcel&id=${id}`, options);
        await expect(page.locator('.details-layout')).toBeVisible();
        await expect(page.locator('[data-i18n="details.parcelOrder.cancel"]')).toHaveCount(canCancel ? 1 : 0);
        await expect(page.locator('.details-comment')).toHaveText(order.description);
        await page.locator('.details-map-disclosure > summary').click();
        await expect(page.locator('.details-map .map-info')).toContainText(/недоступен/);
        if (name === 'своя открытая') await expect(page.locator('.details-parcel-offer-form')).toHaveCount(0);
        if (options.guest || options.account) await expect(page.locator('#details-root')).not.toContainText(sender.phone);
    });
}

test('Отмена убирает заявку из активных и сохраняет её в истории', async t => {
    const { page } = await open(t, `/details.html?type=parcel&id=${id}`);
    await page.locator('[data-i18n="details.parcelOrder.cancel"]').click();
    await page.locator('.uk-modal.uk-open').getByRole('button', { name: 'Да', exact: true }).click();
    await expect(page.locator('.details-head [data-i18n="status.parcelOrder.CANCELLED"]')).toBeVisible();
    await expect(page.locator('[data-i18n="details.parcelOrder.cancel"]')).toHaveCount(0);
    await openMy(page);
    await expect(page.locator('#my-list .order-card')).toHaveCount(0);
    await page.locator('[data-my-scope="history"]').click();
    await expect(page.locator('#my-list [data-i18n="status.parcelOrder.CANCELLED"]')).toBeVisible();
});

test('Поиск поддерживает отдельный фильтр и загрузку следующей страницы без дублей', async t => {
    const { page, state } = await open(t, '/?view=search&mode=parcelOrders', { account: carrier, routes: {
            '/api/parcel-orders': r => {
                const params = new URL(r.request().url()).searchParams;
                const index = Number(params.get('page') || 0);
                return r.fulfill({ json: data([{ ...order, id: index ? '22222222-2222-4222-8222-222222222222' : id }], index, 1, 2) });
            }
        } });
    await choose(page, '#search-from', from.label);
    await page.locator('#search-submit').click();
    await expect.poll(() => state.requests.some(r => r.query.fromLocalityKey === from.localityKey && !r.query.toLocalityKey && !r.query.date)).toBe(true);
    await expect(page.locator('#results .feed-card')).toHaveCount(1);
    await page.locator('#load-more').click();
    await expect(page.locator('#results .feed-card')).toHaveCount(2);
    await expect(page.locator('#load-more')).toBeHidden();
    await page.reload();
    await expect(page.locator('#search-from')).toHaveValue(from.label);
    await expect(page.locator('#results .feed-card')).toHaveCount(1);
});

test('Пользовательский HTML отображается текстом, неизвестная заявка показывает 404', async t => {
    const description = '<img src=x onerror="window.parcelInjected=true">';
    let missing = false;
    const { page } = await open(t, `/details.html?type=parcel&id=${id}`, { routes: {
            [`/api/parcel-orders/${id}`]: r => r.fulfill(missing ? { status: 404, json: { code: 'not_found' } } : { json: { ...order, description } })
        } });
    await expect(page.locator('.details-comment')).toHaveText(description);
    assert.equal(await page.evaluate(() => window.parcelInjected), undefined);
    missing = true;
    await page.reload();
    await expect(page.locator('[data-i18n="details.notFoundTitle"]')).toBeVisible();
});

test('Пустая форма выделяет все обязательные поля, запрос не отправляется', async t => {
    const { page, state } = await open(t, '/create.html?type=parcel');
    await page.locator('#parcel-form [type="submit"]').click();
    for (const name of ['from', 'to', 'category', 'description', 'weightKg', 'date', 'budget']) {
        await expect(page.locator(`#parcel-form [name="${name}"]`)).toHaveAttribute('aria-invalid', 'true');
    }
    assert.equal(state.requests.filter(r => r.method === 'POST').length, 0);
});

test('Сбой поиска показывает ошибку вместо пустой выдачи и допускает повтор', async t => {
    let failed = true;
    const { page } = await open(t, '/?view=search&mode=parcelOrders', { account: carrier, routes: {
            '/api/parcel-orders': r => r.fulfill(failed ? { status: 500, json: { code: 'internal_error' } } : { json: data([order]) })
        } });
    await expect(page.locator('#results .sg-state--error')).toBeVisible();
    await expect(page.locator('#results .sg-state--empty')).toHaveCount(0);
    failed = false;
    await page.locator('#results [data-i18n="states.retry"]').click();
    await expect(page.locator('#results .feed-card')).toHaveCount(1);
});

test('Истечение даты между открытием страницы и отменой обновляет действия', async t => {
    const { page } = await open(t, `/details.html?type=parcel&id=${id}`, { routes: {
            [`/api/parcel-orders/${id}/cancel`]: (r, state) => {
                state.order = { ...state.order, active: false };
                return r.fulfill({ status: 409, json: { code: 'publication_closed' } });
            }
        } });
    await page.locator('[data-i18n="details.parcelOrder.cancel"]').click();
    await page.locator('.uk-modal.uk-open').getByRole('button', { name: 'Да', exact: true }).click();
    await expect(page.locator('[data-i18n="details.parcelOrder.cancel"]')).toHaveCount(0);
    await expect(page.locator('[data-i18n="details.closedByTime"]')).toBeVisible();
    await expect(page.locator('.details-head [data-i18n="status.parcelOrder.OPEN"]')).toBeVisible();
});


test('Предложения посылки: отправитель выбирает одного перевозчика, остальные помечены, контакты открываются после выбора', async t => {
    const first = offerFixture('offer-1', 'driver-1', 'Перевозчик 1');
    const second = offerFixture('offer-2', 'driver-2', 'Перевозчик 2');
    const { page, state } = await open(t, `/details.html?type=parcel&id=${id}`, { offers: [first, second] });

    await expect(page.locator('[data-i18n="details.parcelOffer.choose"]')).toHaveCount(2);
    await expect(page.locator('[data-i18n="details.contacts.show"]')).toHaveCount(0);
    await page.locator('[data-i18n="details.parcelOffer.choose"]').first().click();
    await page.locator('.uk-modal.uk-open').getByRole('button', { name: 'Да', exact: true }).click();

    await expect(page.locator('.details-offer__selected-label')).toBeVisible();
    await expect(page.locator('[data-i18n="status.parcelOffer.NOT_SELECTED"]')).toHaveCount(1);
    await expect(page.locator('[data-i18n="details.parcelOffer.choose"]')).toHaveCount(0);
    await expect(page.locator('[data-i18n="details.parcelOrder.cancel"]')).toBeVisible();
    assert.equal(state.order.status, 'DRIVER_SELECTED');
    assert.deepEqual(state.offers.map(offer => offer.status), ['ACCEPTED', 'NOT_SELECTED']);

    await page.locator('[data-i18n="details.contacts.show"]').click();
    await expect(page.locator('.details-contacts')).toContainText('+996700000099');
});

test('Выбранный перевозчик видит контакты и может завершить доставку', async t => {
    const selected = offerFixture('offer-1', 'driver-1', 'Выбранный перевозчик', 'ACCEPTED');
    const driver = {
        id: 'driver-1', name: 'Выбранный перевозчик', phone: '+996700000099',
        language: 'ru', roles: ['CLIENT', 'DRIVER'],
        vehicle: { type: 'CAR', brand: 'Toyota', model: 'Camry', licensePlate: '01 KG 123 ABC' }
    };
    const { page, state } = await open(t, `/details.html?type=parcel&id=${id}`, {
        account: driver, order: { status: 'DRIVER_SELECTED', active: false }, offers: [selected]
    });

    await expect(page.locator('[data-i18n="details.parcelOrder.complete"]')).toBeVisible();
    await expect(page.locator('[data-i18n="details.parcelOrder.cancel"]')).toBeVisible();
    await page.locator('[data-i18n="details.contacts.show"]').click();
    await expect(page.locator('.details-contacts')).toContainText(sender.phone);

    await page.locator('[data-i18n="details.parcelOrder.complete"]').click();
    await page.locator('.uk-modal.uk-open').getByRole('button', { name: 'Да', exact: true }).click();
    await expect(page.locator('.details-head [data-i18n="status.parcelOrder.COMPLETED"]')).toBeVisible();
    await expect(page.locator('[data-i18n="details.parcelOrder.complete"]')).toHaveCount(0);
    await expect(page.locator('[data-i18n="details.parcelOrder.cancel"]')).toHaveCount(0);
    assert.equal(state.order.status, 'COMPLETED');
});

test('Форма предложения рассчитывает min datetime по Бишкеку, а не по часовому поясу браузера', async t => {
    const driver = {
        id: 'driver-1', name: 'Перевозчик', phone: '+996700000099',
        language: 'ru', roles: ['CLIENT', 'DRIVER'],
        vehicle: { type: 'CAR', brand: 'Toyota', model: 'Camry', licensePlate: '01 KG 123 ABC' }
    };
    const { page } = await open(t, `/details.html?type=parcel&id=${id}`, {
        account: driver, timezone: 'America/Los_Angeles'
    });
    const input = page.locator('[name="pickupAt"]');
    await expect(input).toBeVisible();
    const minValue = await input.getAttribute('min');
    const minInstant = Date.parse(`${minValue}:00+06:00`);
    const elapsed = minInstant - Date.now();
    assert.ok(elapsed >= -5000 && elapsed <= 65000, `min must be approximately the next minute in Bishkek time, elapsed=${elapsed}`);
    await noOverflow(page);
});


test('Ошибка отправки предложения не очищает поля, повторная отправка работает', async t => {
    const driver = {
        id: 'driver-1', name: 'Перевозчик', phone: '+996700000099',
        language: 'ru', roles: ['CLIENT', 'DRIVER'],
        vehicle: { type: 'CAR', brand: 'Toyota', model: 'Camry', licensePlate: '01 KG 123 ABC' }
    };
    const { page, state } = await open(t, `/details.html?type=parcel&id=${id}`, {
        account: driver, failOfferOnce: true
    });
    const form = page.locator('.details-parcel-offer-form');
    await form.locator('[name="price"]').fill('350');
    await form.locator('[name="comment"]').fill('Заберу у подъезда');
    const pickup = await form.locator('[name="pickupAt"]').inputValue();

    await form.locator('[type="submit"]').click();
    await expect(form.locator('.sg-form-alert')).toBeVisible();
    await expect(form.locator('[name="price"]')).toHaveValue('350');
    await expect(form.locator('[name="comment"]')).toHaveValue('Заберу у подъезда');
    await expect(form.locator('[name="pickupAt"]')).toHaveValue(pickup);
    await expect(form.locator('[type="submit"]')).toBeEnabled();

    await form.locator('[type="submit"]').click();
    await expect(page.locator('[data-i18n="details.parcelOffer.pending"]')).toBeVisible();
    assert.equal(state.offers.length, 1);
    assert.equal(state.offers[0].price, '350');
    assert.equal(state.offers[0].comment, 'Заберу у подъезда');
});


for (const [name, orderOverride] of [
    ['отменённая', { status: 'CANCELLED', active: false }],
    ['завершённая', { status: 'COMPLETED', active: false }],
    ['просроченная', { date: '2020-01-01', active: false }]
]) {
    test(`Перевозчик не может предложить доставку по заявке: ${name}`, async t => {
        const driver = {
            id: 'driver-1', name: 'Перевозчик', phone: '+996700000099',
            language: 'ru', roles: ['CLIENT', 'DRIVER'],
            vehicle: { type: 'CAR', brand: 'Toyota', model: 'Camry', licensePlate: '01 KG 123 ABC' }
        };
        const { page } = await open(t, `/details.html?type=parcel&id=${id}`, {
            account: driver, order: orderOverride
        });
        await expect(page.locator('.details-parcel-offer-form')).toHaveCount(0);
        await expect(page.locator('[data-i18n="details.parcelOffer.send"]')).toHaveCount(0);
    });
}

for (const language of ['ru', 'ky']) {
    for (const width of [1280, 360]) {
        test(`Форма предложения посылки: ${language}, ${width}px`, async t => {
            const driver = {
                id: 'driver-1', name: 'Перевозчик', phone: '+996700000099', language,
                roles: ['CLIENT', 'DRIVER'],
                vehicle: { type: 'CAR', brand: 'Toyota', model: 'Camry', licensePlate: '01 KG 123 ABC' }
            };
            const { page } = await open(t, `/details.html?type=parcel&id=${id}`, {
                account: driver, viewport: { width, height: 800 }
            });
            const dictionary = JSON.parse(await fs.readFile(
                path.join(root, `i18n/${language === 'ky' ? 'kg' : 'ru'}.json`), 'utf8'
            ));
            await expect(page.locator('.details-parcel-offer-form')).toBeVisible();
            await expect(page.locator('label[for="parcel-offer-price"]')).toHaveText(dictionary.details.parcelOffer.price);
            await expect(page.locator('[data-i18n="details.parcelOffer.send"]')).toHaveText(dictionary.details.parcelOffer.send);
            await noOverflow(page);
        });
    }
}


test('Водитель ищет посылку по маршруту и дате', async t => {
    const { page, state } = await open(t, '/?view=search&mode=parcelOrders', { account: carrier });
    await expect(page.locator('#results a[href*="type=parcel"]')).toHaveCount(1);
    await choose(page, '#search-from', from.label);
    await choose(page, '#search-to', to.label);
    await page.locator('#search-date').fill(date);
    await page.locator('#search-submit').click();
    await expect.poll(() => state.requests.some(r => r.path === '/api/parcel-orders'
        && r.query.fromLocalityKey === from.localityKey && r.query.toLocalityKey === to.localityKey
        && r.query.date === date)).toBe(true);
    state.order = { ...state.order, status: 'CANCELLED', active: false };
    await page.reload();
    await expect(page.locator('#results .sg-state--empty')).toBeVisible();
});

test('В клиентском режиме предложение перевозки открывается после явного переключения', async t => {
    const { page, state } = await open(t, `/details.html?type=parcel&id=${id}`, { account: carrier, role: 'client' });
    await expect(page.locator('.details-parcel-offer-form')).toHaveCount(0);
    await page.locator('[data-i18n="details.mode.driverAction"]').click();
    await expect(page.locator('.details-parcel-offer-form')).toBeVisible();
    assert.equal(state.requests.filter(r => r.method === 'POST').length, 0);
});

test('Контакты отменённой посылки скрыты, завершённой доступны участнику', async t => {
    const accepted = offerFixture('offer-accepted', carrier.id, carrier.name, 'ACCEPTED');
    const { page, state } = await open(t, `/details.html?type=parcel&id=${id}`, {
        account: carrier, offers: [accepted], order: { status: 'CANCELLED', active: false }
    });
    await expect(page.locator('.details-layout')).toBeVisible();
    await expect(page.locator('[data-i18n="details.contacts.show"]')).toHaveCount(0);
    state.order = { ...state.order, status: 'COMPLETED' };
    await page.reload();
    await expect(page.locator('[data-i18n="details.contacts.show"]')).toBeVisible();
    await expect(page.locator('[data-i18n="details.parcelOrder.complete"]')).toHaveCount(0);
    await expect(page.locator('[data-i18n="details.parcelOrder.cancel"]')).toHaveCount(0);
});
