const { createServer } = require('node:http');
const fs = require('node:fs/promises');
const path = require('node:path');
const assert = require('node:assert/strict');
const { chromium, expect } = require('@playwright/test');
const { test, before, after } = require('node:test');
const root = path.resolve(__dirname, '../../src/main/resources/static');
let browser;
let base;
const id = '11111111-1111-4111-8111-111111111111';
const vehicle = {
    id: 'vehicle',
    type: 'PORTER',
    brand: 'Hyundai',
    model: 'Porter',
    color: 'Белый',
    licensePlate: '01ABC123',
    passengerCapacity: 3,
    loadCapacityKg: '1000.000',
    bodyType: 'REFRIGERATED',
};
const driver = { id: 'driver', name: 'Водитель' };
const client = { id: 'client', name: 'Клиент' };
const account = {
    ...client,
    email: 'client@example.test',
    phone: '+996700123456',
    language: 'ru',
    roles: ['CLIENT'],
    vehicle: null,
};
const point = {
    label: 'Бишкек',
    latitude: 42.87,
    longitude: 74.59,
    localityKey: 'kg:bishkek',
    localityName: 'Бишкек',
};
const trip = {
    id,
    driver,
    vehicle,
    from: point,
    to: { ...point, label: 'Нарын', localityKey: 'kg:naryn', localityName: 'Нарын' },
    departureAt: '2030-10-14T11:00:00+06:00',
    offeredSeats: 3,
    availableSeats: 3,
    pricePerPassenger: '700.00',
    allowsParcels: true,
    allowsBaggage: true,
    status: 'PUBLISHED',
    acceptingRequests: true,
    createdAt: '2026-10-10T12:00:00Z',
};
const parcel = {
    id: 'parcel',
    tripId: id,
    sender: client,
    status: 'PRICE_OFFERED',
    description: 'Посылка',
    price: '300.00',
    createdAt: trip.createdAt,
};
const cargo = {
    id,
    client,
    from: point,
    to: { ...point, label: 'Асанбай' },
    departureAt: trip.departureAt,
    vehicleType: 'PORTER',
    cargoType: 'Мебель',
    weightKg: '150.000',
    dimensions: '200×90×80 см',
    budget: '2000.00',
    status: 'OPEN',
    acceptingOffers: true,
    createdAt: trip.createdAt,
};
const offer = {
    id: 'offer',
    cargoRequestId: id,
    driver,
    vehicle,
    price: '2300.00',
    status: 'PENDING',
    createdAt: trip.createdAt,
};
const pageData = (items) => ({ items, page: 0, size: 50, totalElements: items.length });
const server = createServer(async (req, res) => {
    try {
        const url = new URL(req.url, 'http://localhost');
        const file = path.join(root, url.pathname === '/' ? 'index.html' : url.pathname);
        const data = await fs.readFile(file);
        const type =
            {
                '.html': 'text/html',
                '.js': 'text/javascript',
                '.json': 'application/json',
                '.css': 'text/css',
                '.svg': 'image/svg+xml',
                '.png': 'image/png',
                '.woff2': 'font/woff2',
            }[path.extname(file)] || 'application/octet-stream';
        res.writeHead(200, { 'Content-Type': type + '; charset=utf-8' });
        res.end(data);
    } catch {
        res.writeHead(404);
        res.end();
    }
});

before(async () => {
    await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
    base = `http://127.0.0.1:${server.address().port}`;
    browser = await chromium.launch({
        headless: true,
        executablePath: process.env.E2E_CHROMIUM_PATH,
        args: ['--disable-gpu'],
    });
});
after(async () => {
    await browser?.close();
    await new Promise((resolve) => server.close(resolve));
});
async function open(t, url, custom = {}, viewport = { width: 1280, height: 800 }) {
    const page = await browser.newPage({ viewport });
    const errors = [];
    page.on('pageerror', (e) => errors.push(e.message));
    await page.route('https://**', (r) => r.abort());
    await page.route('**/api/**', async (route) => {
        const p = new URL(route.request().url()).pathname;
        if (custom[p]) return custom[p](route);
        let json;
        if (p === '/api/account') json = account;
        else if (p === '/api/csrf') json = { headerName: 'X-CSRF-TOKEN', token: 'audit' };
        else if (p === '/api/trips/' + id) json = trip;
        else if (p === '/api/cargo-requests/' + id) json = cargo;
        else if (p === '/api/maps/route')
            return route.fulfill({ status: 503, json: { code: 'map_unavailable' } });
        else if (p === '/api/account/language')
            json = { ...account, language: route.request().postDataJSON().language };
        else if (p === '/api/trips') json = pageData([trip]);
        else json = pageData([]);
        return route.fulfill({ json });
    });
    t.after(async () => {
        await page.close();
        assert.deepEqual(errors, []);
    });
    await page.goto(base + url);
    return { page, errors };
}
test('Сбой загрузки поездки показывает ошибку; повтор возвращает заявку', async (t) => {
    let unavailable = true;
    const { page } = await open(t, '/#my', {
        '/api/my/passenger-requests': (r) =>
            r.fulfill({
                json: pageData([
                    {
                        id: 'passenger',
                        tripId: id,
                        status: 'CONFIRMED',
                        agreedPrice: '700.00',
                        createdAt: trip.createdAt,
                    },
                ]),
            }),
        ['/api/trips/' + id]: (r) =>
            r.fulfill(unavailable ? { status: 500, json: { code: 'internal_error' } } : { json: trip }),
    });
    await page.locator('[data-my-tab="requests"]').click();
    await expect(page.locator('#my-list .sg-state--error')).toBeVisible();
    await expect(page.locator('#my-list .sg-state--empty')).toHaveCount(0);
    unavailable = false;
    await page.locator('#my-list [data-i18n="states.retry"]').click();
    await expect(page.locator('#my-list')).toContainText('Бишкек');
    await expect(page.locator('#my-list .sg-state--error')).toHaveCount(0);
});

test('Ошибка аккаунта не подменяет вход; повтор восстанавливает форму', async (t) => {
    let unavailable = true;
    const { page } = await open(t, '/create.html?type=cargo', {
        '/api/account': (r) =>
            r.fulfill(unavailable ? { status: 500, json: { code: 'internal_error' } } : { json: account }),
    });
    await expect(page.locator('#account-load-error')).toBeVisible();
    await expect(page.locator('.sg-account__login')).toHaveCount(0);
    unavailable = false;
    await page.locator('#account-load-error button').click();
    await expect(page.locator('body')).toHaveClass(/is-ready/);
    await expect(page.locator('#account-load-error')).toHaveCount(0);
    await expect(page.locator('#cargo-form')).toBeVisible();
});

test('Ответ 401 по-прежнему открывает страницу гостя', async (t) => {
    const { page } = await open(t, '/create.html?type=cargo', {
        '/api/account': (r) => r.fulfill({ status: 401, json: { code: 'unauthorized' } }),
    });
    await expect(page.locator('.sg-account__login')).toBeVisible();
    await expect(page.locator('#account-load-error')).toHaveCount(0);
});

test('Неудачное сохранение языка можно повторить; после перезагрузки язык сохранён', async (t) => {
    let fail = true;
    let stored = 'ru';
    const { page } = await open(t, '/', {
        '/api/account': (r) => r.fulfill({ json: { ...account, language: stored } }),
        '/api/account/language': (r) => {
            if (fail) return r.fulfill({ status: 500, json: { code: 'internal_error' } });
            stored = r.request().postDataJSON().language;
            return r.fulfill({ json: { ...account, language: stored } });
        },
    });
    await page.locator('.sg-header__lang [data-language="ky"]').click();
    await expect(page.locator('#language-save-error')).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', 'ky');
    fail = false;
    await page.locator('#language-save-error button').click();
    await expect(page.locator('#language-save-error')).toHaveCount(0);
    assert.equal(stored, 'ky');
    await page.reload();
    await expect(page.locator('body')).toHaveClass(/is-ready/);
    await expect(page.locator('html')).toHaveAttribute('lang', 'ky');
});

test('Быстрые переключения языка сохраняются последовательно', async (t) => {
    let release;
    const first = new Promise((resolve) => {
        release = resolve;
    });
    const requests = [];
    let stored = 'ru';
    const { page } = await open(t, '/', {
        '/api/account/language': async (r) => {
            const language = r.request().postDataJSON().language;
            requests.push(language);
            if (requests.length === 1) await first;
            stored = language;
            return r.fulfill({ json: { ...account, language } });
        },
    });
    await page.locator('.sg-header__lang [data-language="ky"]').click();
    await expect.poll(() => requests.length).toBe(1);
    await page.locator('.sg-header__lang [data-language="ru"]').click();
    await expect(page.locator('html')).toHaveAttribute('lang', 'ru');
    assert.deepEqual(requests, ['ky']);
    release();
    await expect.poll(() => stored).toBe('ru');
    await expect.poll(() => requests).toEqual(['ky', 'ru']);
});

for (const [status, allowed] of [
    ['WAITING_PRICE', false],
    ['PRICE_OFFERED', false],
    ['CONFIRMED', true],
]) {
    test(`Отмена посылки водителем при ${status}: ${allowed}`, async (t) => {
        const { page } = await open(t, '/details.html?type=trip&id=' + id, {
            '/api/account': (r) => r.fulfill({ json: { ...account, ...driver, vehicle } }),
            ['/api/trips/' + id + '/parcel-requests']: (r) =>
                r.fulfill({ json: pageData([{ ...parcel, status }]) }),
        });
        await expect(page.locator('.details-layout')).toBeVisible();
        await expect(page.locator('[data-i18n="details.parcel.cancel"]')).toHaveCount(allowed ? 1 : 0);
    });
}

test('Отправитель может отменить посылку с предложенной ценой', async (t) => {
    const { page } = await open(t, '/details.html?type=trip&id=' + id, {
        '/api/my/parcel-requests': (r) => r.fulfill({ json: pageData([parcel]) }),
    });
    await expect(page.locator('[data-i18n="details.parcel.cancel"]')).toHaveCount(1);
});

test('Тип кузова виден в предложении на обоих языках', async (t) => {
    const { page } = await open(t, '/details.html?type=cargo&id=' + id, {
        ['/api/cargo-requests/' + id + '/offers']: (r) => r.fulfill({ json: pageData([offer]) }),
    });
    const body = page.locator('.details-offer [data-i18n="bodyType.REFRIGERATED"]');
    await expect(body).toBeVisible();
    const russian = await body.textContent();
    assert.notEqual(russian, 'bodyType.REFRIGERATED');
    await page.locator('.sg-header__lang [data-language="ky"]').click();
    await expect(page.locator('html')).toHaveAttribute('lang', 'ky');
    const kyrgyz = JSON.parse(await fs.readFile(path.join(root, 'i18n/kg.json'), 'utf8'));
    await expect(body).toHaveText(kyrgyz.bodyType.REFRIGERATED);
});

test('Запоздавший словарь не отменяет последний выбор языка', async t => {
    const { page } = await open(t, '/');
    await expect(page.locator('body')).toHaveClass(/is-ready/);
    let receive;
    const requested = new Promise(resolve => { receive = resolve; });
    await page.route('**/i18n/kg.json', route => receive(route));
    await page.locator('.sg-header__lang [data-language="ky"]').click();
    const delayed = await requested;
    await page.locator('.sg-header__lang [data-language="ru"]').click();
    await delayed.fulfill({ json: JSON.parse(await fs.readFile(path.join(root, 'i18n/kg.json'), 'utf8')) });
    await page.evaluate(async () => {
        await new Promise(resolve => setTimeout(resolve, 100));
    });
    await expect(page.locator('html')).toHaveAttribute('lang', 'ru');
    assert.equal(await page.evaluate(() => localStorage.getItem('sapargo.language')), 'ru');
});

test('Демо карты сохраняет выбранные точки при смене языка', async t => {
    const picked = { from: point, to: trip.to };
    const { page } = await open(t, '/map-demo.html?' + new URLSearchParams({ picked: JSON.stringify(picked) }));
    await expect(page.locator('#route-picker input').first()).toBeVisible();
    await Promise.all([
        page.waitForEvent('framenavigated', frame => frame === page.mainFrame()),
        page.locator('[data-language="ky"]').click(),
    ]);
    await expect(page.locator('html')).toHaveAttribute('lang', 'ky');
    await expect(page.locator('#route-picker input').first()).toHaveAttribute('placeholder', 'Шаар, район же дарек');
    assert.deepEqual(JSON.parse(new URL(page.url()).searchParams.get('picked')), picked);
});
