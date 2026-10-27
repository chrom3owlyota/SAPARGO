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
        else if (p === '/api/reviews/ratings') json = [{ userId: driver.id, average: 4.5, count: 2 }];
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


async function chooseLanguage(page, language) {
    await page.locator('.sg-header__menu').click();
    await page.locator(`#sg-offcanvas [data-language="${language}"]`).click();
    await expect(page.locator('html')).toHaveAttribute('lang', language);
    await page.locator('#sg-offcanvas [data-menu-close]').click();
}

const requestId = '22222222-2222-4222-8222-222222222222';
const reviewPath = `/api/passenger-requests/${requestId}`;
const reviewDate = '2026-10-13T12:00:00+06:00';
const completed = { ...trip, status: 'COMPLETED', acceptingRequests: false };
const passenger = { canReview: true, myReview: null, id: requestId, tripId: id, status: 'COMPLETED', passenger: client, createdAt: reviewDate };
const received = (items, page = 0, total = items.length) => ({ items, page, size: 10, totalElements: total, rating: { average: items.length ? 4.5 : null, count: total } });

function reviewRoutes(extra = {}) {
    return {
        ['/api/trips/' + id]: r => r.fulfill({ json: completed }),
        '/api/my/passenger-requests': r => r.fulfill({ json: pageData([passenger]) }),
        [reviewPath + '/review']: () => { throw new Error('Страница должна использовать состояние из заявки'); },
        ...extra,
    };
}

for (const language of ['ru', 'ky']) {
    test(`Отзыв: ${language}, 360 px, ошибки сохраняют текст, повтор отправляет один запрос`, async t => {
        let posts = 0;
        let reject = true;
        const payloads = [];
        const { page } = await open(t, `/details.html?type=trip&id=${id}`, reviewRoutes({
            [reviewPath + '/reviews']: async r => {
                posts++;
                payloads.push(r.request().postDataJSON());
                if (reject) return r.fulfill({ status: 400, json: { code: 'validation_failed', fieldErrors: { text: 'invalid_length' } } });
                await new Promise(resolve => setTimeout(resolve, 150));
                return r.fulfill({ status: 201, json: { id: 'review', author: client, ...payloads.at(-1), createdAt: reviewDate } });
            },
        }), { width: 360, height: 800 });
        await chooseLanguage(page, language);
        await page.locator('[data-i18n="reviews.leave"]').click();
        const form = page.locator('.review-form');
        await form.locator('[type=submit]').click();
        await expect(form.locator('[name=rating]')).toHaveAttribute('aria-invalid', 'true');
        assert.equal(posts, 0);
        await form.locator('[name=rating]').selectOption('5');
        await form.locator('[name=text]').fill('Хорошая поездка <script>window.bad = true</script>');
        await form.locator('[type=submit]').click();
        await expect(form.locator('[name=text]')).toHaveAttribute('aria-invalid', 'true');
        await expect(form.locator('[data-i18n="fieldErrors.review_text_length"]')).toBeVisible();
        await expect(form.locator('[name=text]')).toHaveValue('Хорошая поездка <script>window.bad = true</script>');
        await chooseLanguage(page, language === 'ru' ? 'ky' : 'ru');
        await expect(form.locator('[name=rating]')).toHaveValue('5');
        await fs.mkdir(path.resolve(__dirname, '../test-results/reviews'), { recursive: true });
        await form.screenshot({ path: path.resolve(__dirname, `../test-results/reviews/form-${language}.png`) });
        reject = false;
        await form.evaluate(node => {
            node.requestSubmit();
            node.requestSubmit();
        });
        await expect(page.locator('.review-own')).toContainText('5 / 5');
        assert.equal(posts, 2);
        assert.equal(payloads[1].rating, 5);
        await expect(page.locator('.review-widget')).toContainText('<script>window.bad = true</script>');
        assert.equal(await page.evaluate(() => window.bad), undefined);
        assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
        await expect(page.locator('[data-i18n="reviews.leave"]')).toHaveCount(0);
    });
}

test('Сохранённый отзыв показывается после новой загрузки страницы', async t => {
    const { page } = await open(t, `/details.html?type=trip&id=${id}`, reviewRoutes({
        '/api/my/passenger-requests': r => r.fulfill({ json: pageData([{ ...passenger, canReview: false,
            myReview: { id: 'review', rating: 4, text: 'Всё хорошо', author: client, createdAt: reviewDate } }]) }),
    }));
    await expect(page.locator('.review-own')).toContainText('4 / 5');
    await page.reload();
    await expect(page.locator('.review-own')).toContainText('4 / 5');
    await expect(page.locator('[data-i18n="reviews.leave"]')).toHaveCount(0);
});

test('Повтор после потерянного ответа загружает уже созданный отзыв', async t => {
    let saved = false;
    const { page } = await open(t, `/details.html?type=trip&id=${id}`, reviewRoutes({
        [reviewPath + '/review']: r => r.fulfill({ json: { canReview: !saved, recipient: driver,
            myReview: saved ? { id: 'review', rating: 5, text: null, author: client, createdAt: reviewDate } : null } }),
        [reviewPath + '/reviews']: r => {
            saved = true;
            return r.fulfill({ status: 409, json: { code: 'review_exists' } });
        },
    }));
    await page.locator('[data-i18n="reviews.leave"]').click();
    await page.locator('.review-form [name=rating]').selectOption('5');
    await page.locator('.review-form [type=submit]').click();
    await expect(page.locator('.review-own')).toContainText('5 / 5');
});

test('Рейтинг в ленте открывает страницы отзывов и безопасно выводит текст', async t => {
    const { page } = await open(t, '/', {
        '/api/users/driver/reviews': r => {
            const number = Number(new URL(r.request().url()).searchParams.get('page'));
            const items = Array.from({ length: number === 0 ? 10 : 1 }, (_, i) => ({
                id: `review-${number}-${i}`, author: { id: 'author', name: `Автор ${number}-${i}` },
                rating: 5, text: '<img src=x onerror="window.bad=true">', createdAt: reviewDate,
            }));
            return r.fulfill({ json: received(items, number, 11) });
        },
    }, { width: 360, height: 800 });
    await expect(page.locator('[data-rating-user=driver]').first()).toContainText('4,5');
    await page.locator('[data-rating-user=driver]').first().click();
    await expect(page.locator('.review-dialog .review-entry')).toHaveCount(10);
    await expect(page.locator('.review-dialog img')).toHaveCount(0);
    await page.locator('[data-i18n="reviews.next"]').click();
    await expect(page.locator('.review-dialog .review-entry')).toHaveCount(1);
    await expect(page.locator('[data-i18n="reviews.previous"]')).toBeEnabled();
    await expect(page.locator('[data-i18n="reviews.next"]')).toBeDisabled();
    await page.locator('[data-language=ky]').first().evaluate(node => node.click());
    await expect(page.locator('[data-i18n="reviews.page"]')).toHaveText('Барак 2');
    assert.equal(await page.locator('.review-dialog').evaluate(node => node.scrollWidth <= node.clientWidth), true);
    await page.keyboard.press('Escape');
    await expect(page.locator('.review-dialog')).toHaveCount(0);
});

test('Пустой рейтинг отличается от ошибки, список можно загрузить повторно', async t => {
    let failure = true;
    const { page } = await open(t, '/', {
        '/api/reviews/ratings': r => r.fulfill({ json: [{ userId: driver.id, average: null, count: 0 }] }),
        '/api/users/driver/reviews': r => r.fulfill(failure ? { status: 503, json: { code: 'request_failed' } } : { json: received([]) }),
    });
    await expect(page.locator('[data-rating-user=driver]').first()).toHaveText('Нет оценок');
    await page.locator('[data-rating-user=driver]').first().click();
    await expect(page.locator('dialog .sg-state--error')).toBeVisible();
    failure = false;
    await page.locator('dialog [data-i18n="states.retry"]').click();
    await expect(page.locator('dialog .review-summary')).toHaveText('Нет оценок');
    await expect(page.locator('dialog .review-entry')).toHaveCount(0);
});

test('Отзывы подключены к завершённой посылке и выбранному грузовому предложению', async t => {
    const { page } = await open(t, `/details.html?type=trip&id=${id}`, reviewRoutes({
        '/api/my/passenger-requests': r => r.fulfill({ json: pageData([]) }),
        '/api/my/parcel-requests': r => r.fulfill({ json: pageData([{ ...parcel, status: 'COMPLETED', canReview: true, myReview: null }]) }),
        ['/api/cargo-requests/' + id]: r => r.fulfill({ json: { ...cargo, status: 'COMPLETED', acceptingOffers: false } }),
        [`/api/cargo-requests/${id}/offers`]: r => r.fulfill({ json: pageData([{ ...offer, status: 'ACCEPTED', canReview: true, myReview: null }]) }),
    }));
    await expect(page.locator('[data-review-type=parcel] [data-i18n="reviews.leave"]')).toBeVisible();
    await page.goto(`${base}/details.html?type=cargo&id=${id}`);
    await expect(page.locator('[data-review-type=cargo] [data-i18n="reviews.leave"]')).toBeVisible();
});

test('Завершённая заявка без права отзыва не показывает форму', async t => {
    const { page } = await open(t, `/details.html?type=trip&id=${id}`, reviewRoutes({
        '/api/my/passenger-requests': r => r.fulfill({ json: pageData([{ ...passenger, canReview: false }]) }),
    }));
    await expect(page.locator('[data-review-type=passenger]')).toHaveCount(1);
    await expect(page.locator('[data-i18n="reviews.leave"]')).toHaveCount(0);
    await expect(page.locator('.review-form')).toHaveCount(0);
});

test('Водитель видит свой отзыв и отдельную форму для второго пассажира', async t => {
    const secondId = '33333333-3333-4333-8333-333333333333';
    let postedTo;
    const { page } = await open(t, `/details.html?type=trip&id=${id}`, reviewRoutes({
        '/api/account': r => r.fulfill({ json: { ...account, ...driver, roles: ['CLIENT', 'DRIVER'], vehicle } }),
        [`/api/trips/${id}/passenger-requests`]: r => r.fulfill({ json: pageData([
            { ...passenger, canReview: false, myReview: { id: 'review', author: driver, rating: 4, createdAt: reviewDate } },
            { ...passenger, id: secondId, passenger: { id: 'second', name: 'Второй пассажир' } },
        ]) }),
        [`/api/passenger-requests/${secondId}/reviews`]: r => {
            postedTo = r.request().url();
            return r.fulfill({ status: 201, json: { id: 'second-review', author: driver, rating: 5, createdAt: reviewDate } });
        },
    }));
    await expect(page.locator(`[data-review-id="${requestId}"] .review-own`)).toContainText('4 / 5');
    const second = page.locator(`[data-review-id="${secondId}"]`);
    await second.locator('[data-i18n="reviews.leave"]').click();
    await expect(second.locator('.review-recipient')).toContainText('Второй пассажир');
    await second.locator('[name=rating]').selectOption('5');
    await second.locator('[type=submit]').click();
    await expect(second.locator('.review-own')).toContainText('5 / 5');
    assert.ok(postedTo.endsWith(`/api/passenger-requests/${secondId}/reviews`));
    await expect(page.locator(`[data-review-id="${requestId}"] .review-own`)).toContainText('4 / 5');
});

for (const language of ['ru', 'ky']) {
    test(`Публичный профиль: ${language}, гость, 360 px, рейтинг и страницы отзывов`, async t => {
        const { page } = await open(t, '/user.html?id=driver', {
            '/api/account': r => r.fulfill({ status: 401, json: { code: 'authentication_required' } }),
            '/api/users/driver': r => r.fulfill({ json: {
                ...driver, registeredAt: reviewDate, vehicle: { type: 'CAR', brand: 'Toyota' },
                completedTransports: 1, rating: 4.5, reviewsCount: 11,
            } }),
            '/api/users/driver/reviews': r => {
                const number = Number(new URL(r.request().url()).searchParams.get('page'));
                return r.fulfill({ json: received(Array.from({ length: number ? 1 : 10 }, (_, i) => ({
                    id: `profile-review-${number}-${i}`, author: client, rating: 5,
                    text: '<script>window.bad=true</script>', createdAt: reviewDate,
                })), number, 11) });
            },
        }, { width: 360, height: 800 });
        await chooseLanguage(page, language);
        await expect(page.locator('.public-profile__stats')).toContainText(/4[,.]5/);
        await expect(page.locator('.public-profile__stat').last()).toContainText('11');
        await expect(page.locator('.review-entry')).toHaveCount(10);
        await page.locator('[data-i18n="reviews.next"]').click();
        await expect(page.locator('.review-entry')).toHaveCount(1);
        await expect(page.locator('[data-i18n="reviews.next"]')).toBeDisabled();
        await expect(page.locator('.review-text')).toHaveText('<script>window.bad=true</script>');
        assert.equal(await page.evaluate(() => window.bad), undefined);
        assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
        await fs.mkdir(path.resolve(__dirname, '../test-results/reviews'), { recursive: true });
        await page.screenshot({ path: path.resolve(__dirname, `../test-results/reviews/profile-${language}.png`), fullPage: true });
    });
}

test('Пустой профиль и ошибка списка отзывов показываются отдельно', async t => {
    let fail = true;
    const { page } = await open(t, '/user.html?id=driver', {
        '/api/users/driver': r => r.fulfill({ json: { ...driver, registeredAt: reviewDate,
            vehicle: null, completedTransports: 0, rating: null, reviewsCount: 0 } }),
        '/api/users/driver/reviews': r => r.fulfill(fail
            ? { status: 503, json: { code: 'internal_error' } } : { json: received([]) }),
    });
    await expect(page.locator('.public-profile__card')).toContainText('Нет оценок');
    await expect(page.locator('.public-profile__reviews .sg-state--error')).toBeVisible();
    fail = false;
    await page.locator('.public-profile__reviews [data-i18n="states.retry"]').click();
    await expect(page.locator('.review-summary')).toHaveText('Нет оценок');
    await expect(page.locator('.review-entry')).toHaveCount(0);
});

for (const type of ['passenger', 'parcel', 'cargo']) {
    test(`История ${type}: отправка, своя оценка и повторное открытие`, async t => {
        const mine = type === 'cargo' ? 'cargo-offers' : `${type}-requests`;
        const targetId = type === 'passenger' ? requestId : type === 'parcel' ? parcel.id : id;
        const submitPath = `/api/${type === 'cargo' ? 'cargo-requests' : mine}/${targetId}/reviews`;
        const viewer = type === 'cargo' ? driver : client;
        const source = type === 'passenger' ? passenger : type === 'parcel' ? parcel : offer;
        let saved = null;
        let posts = 0;
        const { page } = await open(t, '/#my-history', {
            '/api/account': r => r.fulfill({ json: { ...account, ...viewer,
                vehicle: type === 'cargo' ? vehicle : null, roles: type === 'cargo' ? ['CLIENT', 'DRIVER'] : ['CLIENT'] } }),
            ['/api/trips/' + id]: r => r.fulfill({ json: completed }),
            ['/api/cargo-requests/' + id]: r => r.fulfill({ json: { ...cargo, status: 'COMPLETED' } }),
            [`/api/my/${mine}`]: r => {
                assert.equal(new URL(r.request().url()).searchParams.get('scope'), 'history');
                return r.fulfill({ json: pageData([{ ...source,
                    status: type === 'cargo' ? 'ACCEPTED' : 'COMPLETED', canReview: !saved, myReview: saved }]) });
            },
            [submitPath]: r => {
                posts++;
                saved = { id: 'history-review', author: viewer, ...r.request().postDataJSON(), createdAt: reviewDate };
                return r.fulfill({ status: 201, json: saved });
            },
        }, { width: 360, height: 800 });
        if (type === 'cargo') await page.locator('[data-role-choice="driver"]').click();
        await page.locator('[data-my-tab="requests"]').click();
        const widget = page.locator(`[data-review-type="${type}"]`);
        await widget.locator('[data-i18n="reviews.leave"]').click();
        await widget.locator('[name=rating]').selectOption('5');
        await widget.locator('[name=text]').fill('Доставили вовремя');
        await chooseLanguage(page, 'ky');
        await expect(widget.locator('[name=text]')).toHaveValue('Доставили вовремя');
        await widget.locator('[type=submit]').click();
        await expect(widget.locator('.review-own')).toContainText('5 / 5');
        assert.equal(posts, 1);
        assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
        await page.reload();
        await page.locator('[data-my-tab="requests"]').click();
        await expect(widget.locator('.review-own')).toContainText('5 / 5');
        await expect(widget.locator('[data-i18n="reviews.leave"]')).toHaveCount(0);
    });
}

test('История водителя: пассажиры и посылки оцениваются отдельно, ошибка допускает повтор', async t => {
    let fail = true;
    let calls = 0;
    const second = { id: 'second', name: 'Второй пассажир' };
    const { page } = await open(t, '/#my-history', {
        '/api/account': r => r.fulfill({ json: { ...account, ...driver, vehicle, roles: ['CLIENT', 'DRIVER'] } }),
        '/api/my/trips': r => r.fulfill({ json: pageData([completed]) }),
        [`/api/trips/${id}/passenger-requests`]: r => {
            calls++;
            return r.fulfill(fail ? { status: 503, json: { code: 'internal_error' } } : { json: pageData([
                { ...passenger, canReview: false, myReview: { rating: 4, author: driver, createdAt: reviewDate } },
                { ...passenger, id: 'second-request', passenger: second },
                { ...passenger, id: 'cancelled-request', status: 'CANCELLED', canReview: false },
            ]) });
        },
        [`/api/trips/${id}/parcel-requests`]: r => r.fulfill({ json: pageData([
            { ...parcel, status: 'COMPLETED', canReview: true, myReview: null },
        ]) }),
        '/api/passenger-requests/second-request/reviews': r => r.fulfill({ status: 201,
            json: { rating: 5, author: driver, createdAt: reviewDate } }),
    }, { width: 360, height: 800 });
    await page.locator('[data-role-choice="driver"]').click();
    await expect(page.locator('#my-list .sg-state--error')).toBeVisible();
    assert.ok(calls > 0);
    fail = false;
    await page.locator('#my-list [data-i18n="states.retry"]').click();
    await expect(page.locator('#my-list .order-card__reviews [data-review-type]')).toHaveCount(3);
    await expect(page.locator(`[data-review-id="${requestId}"] .review-own`)).toContainText('4 / 5');
    await expect(page.locator('[data-review-id="cancelled-request"]')).toHaveCount(0);
    const widget = page.locator('[data-review-id="second-request"]');
    await widget.locator('[data-i18n="reviews.leave"]').click();
    await expect(widget.locator('.review-recipient')).toContainText(second.name);
    await widget.locator('[name=rating]').selectOption('5');
    await widget.locator('[type=submit]').click();
    await expect(widget.locator('.review-own')).toContainText('5 / 5');
    await expect(page.locator('[data-review-type="parcel"] [data-i18n="reviews.leave"]')).toBeVisible();
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
    await page.screenshot({ path: path.resolve(__dirname, '../test-results/reviews/driver-history.png'), fullPage: true });
});

test('История клиента груза: отзыв только выбранному водителю, отменённая публикация без отзывов', async t => {
    const { page } = await open(t, '/#my-history', {
        '/api/my/cargo-requests': r => r.fulfill({ json: pageData([
            { ...cargo, status: 'COMPLETED' }, { ...cargo, id: 'cancelled-cargo', status: 'CANCELLED' },
        ]) }),
        [`/api/cargo-requests/${id}/offers`]: r => r.fulfill({ json: pageData([
            { ...offer, status: 'ACCEPTED', canReview: true, myReview: null },
            { ...offer, id: 'other-offer', status: 'NOT_SELECTED', canReview: false, myReview: null },
        ]) }),
    });
    await expect(page.locator('#my-list .order-card')).toHaveCount(2);
    await expect(page.locator('#my-list .order-card__reviews [data-review-type]')).toHaveCount(1);
    const widget = page.locator(`[data-review-type="cargo"][data-review-id="${id}"]`);
    await widget.locator('[data-i18n="reviews.leave"]').click();
    await expect(widget.locator('.review-recipient')).toContainText(driver.name);
});
