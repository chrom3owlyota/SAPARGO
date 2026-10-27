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
const driver = { id: 'driver', name: 'Водитель' };
const vehicle = { type: 'CAR', brand: 'Toyota', model: 'Camry', color: 'Белый', passengerCapacity: 4 };
const account = { ...driver, roles: ['CLIENT', 'DRIVER'], email: 'driver@example.test', phone: '+996700123456', language: 'ru', vehicle };
const trip = {
    id, from, to, driver, vehicle, departureAt: '2099-10-21T10:00:00+06:00',
    status: 'PUBLISHED', acceptingRequests: true, offeredSeats: 3, availableSeats: 3,
    pricePerPassenger: '500.00', allowsBaggage: true, allowsParcels: true,
    allowsSmallCargo: false, allowsPickupAtAddress: false, comment: 'Встреча у вокзала'
};
const matches = {
    tripId: id, dateFrom: '2099-10-20', dateTo: '2099-10-22', availableSeats: 3,
    rideRequests: [{
        id: '22222222-2222-4222-8222-222222222222', passenger: { id: 'client', name: 'Пассажир' },
        from, to, departureAt: trip.departureAt, passengers: 2, baggage: true, desiredPrice: '500.00'
    }],
    parcelOrders: [], cargoRequests: []
};
const emptyPage = { items: [], page: 0, size: 20, totalElements: 0 };
let browser, base;
const server = createServer(async (req, res) => {
    try {
        const pathname = new URL(req.url, 'http://localhost').pathname;
        const file = path.join(root, pathname === '/' ? 'index.html' : pathname);
        const content = await fs.readFile(file);
        const type = { '.html': 'text/html', '.js': 'text/javascript', '.json': 'application/json', '.css': 'text/css', '.png': 'image/png', '.woff2': 'font/woff2' }[path.extname(file)] || 'application/octet-stream';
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

async function open(t, options = {}) {
    const page = await browser.newPage({ viewport: { width: options.width || 360, height: 800 } });
    page.setDefaultTimeout(6000);
    let release;
    const gate = options.delay ? new Promise(resolve => { release = resolve; }) : Promise.resolve();
    const state = { errors: [], unknown: [], matchesCalls: 0, mapCalls: 0, release: () => release?.() };
    page.on('pageerror', error => state.errors.push(error.message));
    await page.route('https://**', route => route.abort());
    await page.route('**/api/**', async route => {
        const p = new URL(route.request().url()).pathname;
        if (p === '/api/account') return route.fulfill(options.guest
            ? { status: 401, json: { code: 'authentication_required' } }
            : { json: { ...account, language: options.language || 'ru' } });
        if (p === `/api/trips/${id}`) return route.fulfill({ json: { ...trip, ...options.trip } });
        if (p === `/api/trips/${id}/matches`) {
            state.matchesCalls++;
            await gate;
            if (options.failOnce && state.matchesCalls === 1) return route.fulfill({ status: 503, json: { code: 'internal_error' } });
            return route.fulfill({ json: matches });
        }
        if ([`/api/trips/${id}/passenger-requests`, `/api/trips/${id}/parcel-requests`, '/api/ride-requests', '/api/parcel-orders'].includes(p)) {
            return route.fulfill({ json: emptyPage });
        }
        if (p === '/api/reviews/ratings') return route.fulfill({ json: [] });
        if (p === '/api/maps/route') {
            state.mapCalls++;
            return route.fulfill({ status: 503, json: { code: 'map_unavailable' } });
        }
        state.unknown.push(p);
        return route.fulfill({ status: 404, json: { code: 'not_found' } });
    });
    t.after(async () => {
        state.release();
        await page.close();
        assert.deepEqual(state.errors, []);
        assert.deepEqual(state.unknown, []);
    });
    await page.goto(`${base}/details.html?type=trip&id=${id}`);
    await expect(page.locator('body')).toHaveClass(/is-ready/);
    return { page, state };
}

for (const language of ['ru', 'ky']) {
    test(`Карточка поездки доступна, пока подбор загружается; ${language}, 360px`, async t => {
        const { page, state } = await open(t, { language, delay: true });
        try {
            await expect.poll(() => state.matchesCalls).toBe(1);
            await expect(page.locator('.details-head h1')).toContainText(from.label);
            await expect(page.locator('[data-i18n="details.manage.saveSeats"]')).toBeVisible();
            assert.equal(state.mapCalls, 0);
            await page.locator('.details-map-disclosure > summary').click();
            await expect(page.locator('.details-map .map-info')).toContainText(/недоступен|жеткиликсиз/);
            assert.equal(state.mapCalls, 1);
            await expect(page.locator('.route-matches__body')).toHaveAttribute('aria-busy', 'true');
            await expect(page.locator('.route-matches .sg-state--loading')).toBeVisible();
            state.release();
            await expect(page.locator('.route-matches__item')).toHaveCount(1);
            const dictionary = JSON.parse(await fs.readFile(path.join(root, `i18n/${language === 'ky' ? 'kg' : 'ru'}.json`), 'utf8'));
            await expect(page.locator('.route-matches [data-i18n="routeMatches.open"]')).toHaveText(dictionary.routeMatches.open);
            await expect(page.locator('.route-matches__body')).not.toHaveAttribute('aria-busy', 'true');
            await expect(page.locator('.return-trip')).toHaveCount(0);
            const sizes = await page.evaluate(() => ({ width: document.documentElement.scrollWidth, viewport: document.documentElement.clientWidth }));
            assert.ok(sizes.width <= sizes.viewport + 1, JSON.stringify(sizes));
        } finally {
            state.release();
        }
    });
}

test('Ошибка подбора не скрывает поездку; повтор загружает заказы', async t => {
    const { page, state } = await open(t, { failOnce: true });
    await expect(page.locator('.details-card')).toBeVisible();
    await expect(page.locator('.route-matches .sg-state--error')).toBeVisible();
    await page.locator('.route-matches [data-i18n="states.retry"]').click();
    await expect(page.locator('.route-matches__item')).toHaveCount(1);
    assert.equal(state.matchesCalls, 2);
});

test('Завершённая поездка показывает обратный путь вместо подбора', async t => {
    const { page, state } = await open(t, { trip: { status: 'COMPLETED', acceptingRequests: false } });
    await expect(page.locator('.details-card')).toBeVisible();
    await expect(page.locator('.return-trip')).toBeVisible();
    await expect(page.locator('.route-matches')).toHaveCount(0);
    assert.equal(state.matchesCalls, 0);
});

test('Гостю не показывается подбор заказов водителя', async t => {
    const { page, state } = await open(t, { guest: true });
    await expect(page.locator('.details-card')).toBeVisible();
    await expect(page.locator('.route-matches')).toHaveCount(0);
    assert.equal(state.matchesCalls, 0);
});
