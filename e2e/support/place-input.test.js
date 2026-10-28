const { createServer } = require('node:http');
const fs = require('node:fs/promises');
const path = require('node:path');
const assert = require('node:assert/strict');
const { test, before, after } = require('node:test');
const { chromium, expect } = require('@playwright/test');

const root = path.resolve(__dirname, '../../src/main/resources/static');
const bishkek = { label: 'Бишкек', latitude: 42.8746, longitude: 74.5698, localityKey: 'kg:bishkek', localityName: 'Бишкек' };
const naryn = { label: 'Нарын', latitude: 41.4287, longitude: 75.9911, localityKey: 'kg:naryn', localityName: 'Нарын' };
const html = `<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"><link rel="stylesheet" href="/css/common.css"><link rel="stylesheet" href="/css/map.css"></head>
<body class="is-ready"><main style="padding:20px;max-width:560px;margin:auto"><form id="form">
<div class="sg-field"><label for="from">Откуда</label><input class="sg-input" id="from"></div>
<div class="sg-field"><label for="to">Куда</label><input class="sg-input" id="to"></div>
<button type="submit">Отправить</button></form><button id="outside">Вне формы</button><div id="picker"></div></main></body></html>`;
let server, browser, base;
before(async () => {
    server = createServer(async (req, res) => {
        try {
            const name = new URL(req.url, 'http://localhost').pathname;
            const body = name === '/' ? html : await fs.readFile(path.join(root, name));
            const type = name === '/' ? 'text/html' : ({ '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json', '.woff2': 'font/woff2' }[path.extname(name)] || 'application/octet-stream');
            res.writeHead(200, { 'Content-Type': type }); res.end(body);
        } catch { res.writeHead(404); res.end(); }
    });
    await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
    base = `http://127.0.0.1:${server.address().port}`;
    browser = await chromium.launch({ headless: true, executablePath: process.env.E2E_CHROMIUM_PATH });
});
after(async () => { await browser?.close(); if (server) await new Promise(resolve => server.close(resolve)); });

async function open(t, handler, width = 1280) {
    const page = await browser.newPage({ viewport: { width, height: 800 } });
    const requests = [], errors = [];
    page.on('pageerror', error => errors.push(error.message));
    await page.route('**/api/maps/places?**', route => {
        const query = Object.fromEntries(new URL(route.request().url()).searchParams);
        requests.push(query);
        return handler ? handler(route, query) : route.fulfill({ json: { items: [bishkek, naryn] } });
    });
    await page.goto(base);
    await page.evaluate(async () => {
        await (await import('/js/i18n.js')).initI18n();
        const { bindPlaceInput, getPlace, setPlace } = await import('/js/place-input.js');
        window.readPlace = () => getPlace(document.querySelector('#from'));
        window.restorePlace = place => setPlace(document.querySelector('#from'), place);
        window.submits = 0;
        document.querySelector('form').addEventListener('submit', event => { event.preventDefault(); window.submits++; });
        for (const input of document.querySelectorAll('input')) bindPlaceInput(input);
    });
    t.after(async () => { await page.close(); assert.deepEqual(errors, []); });
    return { page, requests, input: page.locator('#from'), popup: page.locator('#from').locator('..').locator('.sg-place-search') };
}

test('Подсказки появляются после паузы, без кнопки и лишних запросов', async t => {
    const { page, input, requests } = await open(t);
    await input.fill('Б');
    await page.waitForTimeout(600);
    assert.equal(requests.length, 0);
    await input.fill('Би');
    await input.fill('Биш');
    await input.fill('Бишкек');
    await expect(page.getByRole('option', { name: 'Бишкек', exact: true })).toBeVisible();
    assert.deepEqual(requests, [{ q: 'Бишкек', language: 'ru', suggest: 'true' }]);
    assert.equal(await page.evaluate(() => window.readPlace()), null);
    await page.getByRole('option', { name: 'Бишкек', exact: true }).click();
    assert.deepEqual(await page.evaluate(() => window.readPlace()), bishkek);
    await input.fill('Бишкек другой адрес');
    assert.equal(await page.evaluate(() => window.readPlace()), null);
    await input.fill('');
    await expect(input).toHaveAttribute('aria-expanded', 'false');
    await page.waitForTimeout(600);
    assert.equal(requests.length, 1);
});

test('Стрелки и Enter выбирают адрес, Escape закрывает список без отправки формы', async t => {
    const { page, input, popup } = await open(t);
    await input.fill('Город');
    await expect(page.getByRole('option')).toHaveCount(2);
    await input.press('ArrowUp');
    await input.press('Enter');
    await expect(input).toHaveValue('Нарын');
    assert.equal(await page.evaluate(() => window.submits), 0);
    await input.fill('Другой');
    await expect(page.getByRole('option')).toHaveCount(2);
    await input.press('Escape');
    await expect(popup).toBeHidden();
    await page.waitForTimeout(600);
    await expect(popup).toBeHidden();
});

test('Запоздалый ответ не заменяет подсказки для нового текста', async t => {
    let oldRoute;
    const pending = new Promise(resolve => { oldRoute = resolve; });
    const { page, input } = await open(t, (route, query) => {
        if (query.q === 'Старый') oldRoute(route);
        else return route.fulfill({ json: { items: [naryn] } });
    });
    await page.evaluate(() => {
        const original = window.fetch;
        window.fetch = (url, options) => original(url, { ...options, signal: undefined });
    });
    await input.fill('Старый');
    const delayed = await pending;
    await input.fill('Новый');
    await expect(page.getByRole('option', { name: 'Нарын' })).toBeVisible();
    await delayed.fulfill({ json: { items: [bishkek] } });
    await page.waitForTimeout(150);
    await expect(page.getByRole('option')).toHaveText(['Нарын']);
});

for (const failure of ['empty', 'unavailable']) test(`Ошибка/пустой поиск сохраняет текст; запасной поиск только по кнопке: ${failure}`, async t => {
    const { page, input, requests } = await open(t, (route, query) => {
        if (!query.suggest) return route.fulfill({ json: { items: [bishkek] } });
        return route.fulfill(failure === 'empty' ? { json: { items: [] } } : { status: 503, json: { code: 'map_unavailable' } });
    });
    await input.fill('Адрес');
    await expect(page.getByRole('button', { name: 'Найти адрес' })).toBeVisible();
    await expect(input).toHaveValue('Адрес');
    assert.equal(requests.length, 1);
    assert.equal(requests[0].suggest, 'true');
    await page.getByRole('button', { name: 'Найти адрес' }).click();
    await expect(page.getByRole('option', { name: 'Бишкек' })).toBeVisible();
    assert.equal(requests.length, 2);
    assert.equal(requests[1].suggest, undefined);
});

test('Уход из поля отменяет отложенный поиск; восстановление и сброс очищают выбор', async t => {
    const { page, input, requests } = await open(t);
    await input.fill('Бишкек');
    await page.locator('#outside').click();
    await page.waitForTimeout(600);
    assert.equal(requests.length, 0);
    await input.fill('Новый');
    await page.evaluate(place => window.restorePlace(place), bishkek);
    await page.waitForTimeout(600);
    assert.equal(requests.length, 0);
    assert.deepEqual(await page.evaluate(() => window.readPlace()), bishkek);
    await page.evaluate(() => document.querySelector('form').reset());
    await expect(input).toHaveValue('');
    assert.equal(await page.evaluate(() => window.readPlace()), null);
});

test('При смене языка текст сохраняется и подсказки запрашиваются заново', async t => {
    const { page, input, requests } = await open(t);
    await input.fill('Бишкек');
    await expect(page.getByRole('option')).toHaveCount(2);
    await page.evaluate(async () => (await import('/js/i18n.js')).setLanguage('ky'));
    await expect(page.getByRole('option')).toHaveCount(2);
    await expect.poll(() => requests.at(-1).language).toBe('ky');
    await expect(input).toHaveValue('Бишкек');
    await expect(page.getByRole('listbox')).toHaveAttribute('aria-label', 'Дарек сунуштары');
});

for (const width of [360, 1280]) test(`Длинный адрес остаётся внутри выпадающего списка: ${width}px`, async t => {
    const { page, input, popup } = await open(t, route => route.fulfill({ json: { items: [{ ...bishkek, label: 'Длинныйадрес'.repeat(20) }] } }), width);
    await input.fill('Адрес');
    await expect(page.getByRole('option')).toBeVisible();
    const box = await popup.boundingBox();
    assert.ok(box.x >= 0 && box.x + box.width <= width);
    const sizes = await page.evaluate(() => ({ width: document.documentElement.scrollWidth, viewport: innerWidth }));
    assert.ok(sizes.width <= sizes.viewport);
    await fs.mkdir(path.resolve(__dirname, '../test-results/autocomplete'), { recursive: true });
    await page.screenshot({ path: path.resolve(__dirname, `../test-results/autocomplete/places-${width}.png`) });
});

test('Отдельный выбор маршрута использует те же автоматические подсказки', async t => {
    const { page } = await open(t);
    await page.evaluate(async () => {
        const { initRoutePicker } = await import('/js/map.js');
        window.picker = initRoutePicker(document.querySelector('#picker'));
    });
    const fields = page.locator('#picker .map-field');
    for (const [index, place] of [[0, bishkek], [1, naryn]]) {
        await fields.nth(index).locator('input').fill(place.label);
        await fields.nth(index).getByRole('option', { name: place.label, exact: true }).click();
    }
    assert.deepEqual(await page.evaluate(() => window.picker.getPoints()), { from: bishkek, to: naryn });
});
