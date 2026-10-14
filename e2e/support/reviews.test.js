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
        await page.locator(`.sg-footer__lang [data-language="${language}"]`).click();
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
        await page.locator(`.sg-footer__lang [data-language="${language === 'ru' ? 'ky' : 'ru'}"]`).click();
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
    await expect(page.locator('dialog .review-entry')).toHaveCount(10);
    await expect(page.locator('dialog img')).toHaveCount(0);
    await page.locator('[data-i18n="reviews.next"]').click();
    await expect(page.locator('dialog .review-entry')).toHaveCount(1);
    await expect(page.locator('[data-i18n="reviews.previous"]')).toBeEnabled();
    await expect(page.locator('[data-i18n="reviews.next"]')).toBeDisabled();
    await page.locator('[data-language=ky]').first().evaluate(node => node.click());
    await expect(page.locator('[data-i18n="reviews.page"]')).toHaveText('Барак 2');
    assert.equal(await page.locator('dialog').evaluate(node => node.scrollWidth <= node.clientWidth), true);
    await page.keyboard.press('Escape');
    await expect(page.locator('dialog')).toHaveCount(0);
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
