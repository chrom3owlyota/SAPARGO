const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const { createServer } = require('node:http');
const { readFile } = require('node:fs/promises');
const path = require('node:path');
const { chromium } = require('@playwright/test');

const root = path.resolve(__dirname, '../../src/main/resources/static');
const assets = new Set(['/js/map.js', '/js/place-input.js', '/js/services.js', '/js/ui.js', '/js/icons.js', '/js/api.js', '/js/i18n.js', '/i18n/ru.json', '/i18n/kg.json', '/vendor/leaflet/leaflet.js', '/vendor/leaflet/leaflet.css']);
const html = '<!doctype html><html><head><link rel="stylesheet" href="/vendor/leaflet/leaflet.css"><style>.map-canvas{height:400px;width:600px}</style></head><body><div id="route"></div><script src="/vendor/leaflet/leaflet.js"></script></body></html>';
const routeData = {
    distanceMeters: 12000,
    durationSeconds: 900,
    geometry: { type: 'LineString', coordinates: [[74.60, 42.87], [74.63, 42.90]] }
};
let server;
let browser;
let baseURL;

before(async () => {
    server = createServer(async (request, response) => {
        const pathname = new URL(request.url, 'http://localhost').pathname;
        if (pathname === '/') {
            response.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
            response.end(html);
            return;
        }
        if (!assets.has(pathname)) {
            response.writeHead(404);
            response.end();
            return;
        }
        try {
            const source = await readFile(path.join(root, pathname));
            response.writeHead(200, { 'Content-Type': pathname.endsWith('.css') ? 'text/css' : 'text/javascript' });
            response.end(source);
        } catch {
            response.writeHead(500);
            response.end();
        }
    });
    await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
    baseURL = `http://127.0.0.1:${server.address().port}`;
    browser = await chromium.launch({
        headless: true,
        executablePath: process.env.E2E_CHROMIUM_PATH,
        args: ['--disable-gpu']
    });
});

after(async () => {
    await browser?.close();
    if (server) await new Promise(resolve => server.close(resolve));
});

async function pageFor(t, routeHandler = route => route.fulfill({ json: routeData })) {
    const page = await browser.newPage();
    const errors = [];
    page.on('pageerror', error => errors.push(error.stack || error.message));
    t.after(async () => {
        await page.close();
        assert.deepEqual(errors, []);
    });
    await page.route('https://tile.openstreetmap.org/**', route => route.abort());
    await page.route('**/api/maps/route?**', routeHandler);
    await page.goto(baseURL);
    await page.evaluate(async () => {
        await (await import('/js/i18n.js')).initI18n();
        const { showSavedRoute } = await import('/js/map.js');
        const from = { label: 'А', localityName: 'Бишкек', latitude: 42.87, longitude: 74.60 };
        const to = { label: 'Б', localityName: 'Бишкек', latitude: 42.90, longitude: 74.63 };
        window.mount = () => showSavedRoute(document.querySelector('#route'), from, to);
        window.dispose = window.mount();
    });
    return page;
}

async function routeReady(page) {
    await page.waitForFunction(() => document.querySelector('.map-info')?.textContent.includes('Расстояние: 12 км'));
    assert.ok(await page.locator('.leaflet-overlay-pane path').count() > 0);
}

test('Карту можно удалить во время изменения масштаба и создать снова', async t => {
    const page = await pageFor(t);
    await routeReady(page);
    await page.evaluate(() => new Promise(resolve => {
        document.querySelector('.leaflet-control-zoom-in').click();
        requestAnimationFrame(() => {
            window.dispose();
            document.querySelector('#route').replaceChildren();
            resolve();
        });
    }));
    await page.waitForTimeout(350);
    await page.evaluate(() => { window.dispose = window.mount(); });
    await routeReady(page);
});

test('Запоздавший маршрут удалённой карты не меняет новую карту', async t => {
    let firstRoute;
    const requested = new Promise(resolve => { firstRoute = resolve; });
    let count = 0;
    const page = await pageFor(t, route => {
        if (++count === 1) firstRoute(route);
        else return route.fulfill({ json: routeData });
    });
    const pending = await requested;
    await page.evaluate(() => {
        window.dispose();
        window.dispose = window.mount();
    });
    await routeReady(page);
    await pending.fulfill({ json: { ...routeData, distanceMeters: 99000 } });
    await page.waitForTimeout(350);
    await routeReady(page);
});

test('Повторное удаление старой карты не удаляет её замену', async t => {
    const page = await pageFor(t);
    await routeReady(page);
    await page.evaluate(() => {
        const previous = window.dispose;
        previous();
        window.dispose = window.mount();
        previous();
    });
    await routeReady(page);
    assert.equal(await page.locator('.leaflet-container').count(), 1);
});

test('Маршрут использует общий кыргызский словарь', async t => {
    const page = await pageFor(t);
    await routeReady(page);
    await page.evaluate(async () => {
        await (await import('/js/i18n.js')).setLanguage('ky');
        window.dispose();
        window.dispose = window.mount();
    });
    await page.waitForFunction(() => document.querySelector('.map-info')?.textContent.includes('Аралык: 12 км'));
    assert.match(await page.locator('.map-info').innerText(), /15 мүн/);
});
