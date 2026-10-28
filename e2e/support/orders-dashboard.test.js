const { test, before, beforeEach } = require('node:test');
const assert = require('node:assert/strict');

let loadOrders;
let routes;
let calls;
const client = { id: 'client', name: 'Айдана' };
const driver = { id: 'driver', name: 'Бакыт', vehicle: { type: 'CAR', brand: 'Toyota', model: 'Camry' } };
const from = { label: 'Бишкек', localityName: 'Бишкек' };
const to = { label: 'Нарын', localityName: 'Нарын' };
const publication = (id, extra = {}) => ({ id, from, to, status: 'OPEN', active: true, budget: 500, createdAt: '2026-10-20T12:00:00+06:00', ...extra });
const transport = (id, extra = {}) => publication(id, { driver, vehicle: driver.vehicle, mode: 'ROUTE', priceUnit: 'PER_TRIP', price: 1200, availableFrom: '2026-10-28T12:00:00+06:00', availableUntil: '2026-10-29T12:00:00+06:00', ...extra });
const page = items => ({ items, totalElements: items.length });

before(async () => {
    globalThis.document = new EventTarget();
    globalThis.window = { location: { origin: 'http://localhost' } };
    ({ loadOrders } = await import('../../src/main/resources/static/js/orders-dashboard.js'));
});

beforeEach(() => {
    routes = new Map();
    calls = [];
    globalThis.fetch = async path => {
        const url = new URL(path, 'http://localhost');
        calls.push(url);
        const route = routes.get(url.pathname);
        let result;
        if (route !== undefined) result = typeof route === 'function' ? route(url.searchParams) : route;
        else if (url.pathname.startsWith('/api/my/')) result = page([]);
        else throw new Error(`Unexpected request: ${path}`);
        return new Response(JSON.stringify(result), { status: 200, headers: { 'content-type': 'application/json' } });
    };
});

test('Гость не вызывает личные API', async () => {
    assert.deepEqual(await loadOrders(null, 'client'), { orders: [], publications: [] });
    assert.equal(calls.length, 0);
});

test('Предложения сгруппированы по объявлению; сумма выбранного предложения не подменяется бюджетом', async () => {
    routes.set('/api/my/cargo-requests', page([
        publication('waiting', { client }),
        publication('offers', { client }),
        publication('agreed', { client, status: 'DRIVER_SELECTED' })
    ]));
    routes.set('/api/cargo-requests/waiting/offers', page([]));
    routes.set('/api/cargo-requests/offers/offers', page([
        { id: 'a', status: 'PENDING', price: 600, driver },
        { id: 'b', status: 'PENDING', price: 800, driver }
    ]));
    routes.set('/api/cargo-requests/agreed/offers', page([{ id: 'c', status: 'ACCEPTED', price: 0, driver, vehicle: driver.vehicle }]));
    const result = await loadOrders(client, 'client');
    assert.equal(result.publications.length, 3);
    assert.deepEqual(result.orders.map(record => record.id), ['cargo:offers', 'cargo:agreed']);
    assert.equal(result.orders[0].offerCount, 2);
    assert.equal(result.orders[0].priceKey, 'my.budget');
    assert.equal(result.orders[1].price, 0);
    assert.equal(result.orders[1].priceKey, 'my.price');
    assert.equal(result.orders[1].person.id, driver.id);
});

test('Принятые предложения завершённых заказов остаются в истории с итоговым статусом', async () => {
    for (const [type, collection, parent] of [
        ['cargo', 'cargo-offers', 'cargo-requests'],
        ['ride', 'ride-offers', 'ride-requests'],
        ['parcel', 'parcel-offers', 'parcel-orders']
    ]) {
        const parentKey = type === 'cargo' ? 'cargoRequestId' : type === 'ride' ? 'rideRequestId' : 'parcelOrderId';
        routes.set(`/api/my/${collection}`, params => {
            assert.equal(params.get('scope'), 'history');
            return page([{ id: type, [parentKey]: type, status: 'ACCEPTED', price: 750 }]);
        });
        routes.set(`/api/${parent}/${type}`, publication(type, { client, sender: client, passenger: client, status: 'COMPLETED', active: false }));
    }
    const { orders } = await loadOrders(driver, 'driver', 'history');
    assert.equal(orders.length, 3);
    for (const record of orders) {
        assert.equal(record.group, 'history');
        assert.match(record.statusKey, /\.COMPLETED$/);
        assert.equal(record.price, 750);
    }
});

test('Режимы разделяют входящие и исходящие запросы свободного транспорта одного аккаунта', async () => {
    const otherDriver = { id: 'other-driver', name: 'Другой водитель' };
    routes.set('/api/my/free-transports', page([
        transport('own'), transport('withdrawn', { status: 'WITHDRAWN', active: false })
    ]));
    routes.set('/api/free-transports/own', transport('own'));
    routes.set('/api/free-transports/withdrawn', transport('withdrawn', { status: 'WITHDRAWN', active: false }));
    routes.set('/api/free-transports/foreign', transport('foreign', { driver: otherDriver, priceUnit: 'NEGOTIABLE', price: null }));
    routes.set('/api/my/free-transport-requests', page([
        { id: 'in1', freeTransportId: 'own', client, status: 'PENDING' },
        { id: 'in2', freeTransportId: 'own', client: { id: 'client2' }, status: 'PENDING' },
        { id: 'accepted', freeTransportId: 'withdrawn', client, status: 'ACCEPTED', date: '2026-10-28' },
        { id: 'out', freeTransportId: 'foreign', client: driver, status: 'PENDING' }
    ]));
    const driving = await loadOrders(driver, 'driver');
    assert.equal(driving.orders.length, 2);
    assert.equal(driving.orders[0].requestCount, 2);
    assert.equal(driving.orders[1].group, 'agreed');
    assert.equal(driving.publications.length, 1);
    const travelling = await loadOrders(driver, 'client');
    assert.deepEqual(travelling.orders.map(record => record.id), ['free-request:out']);
    assert.equal(travelling.orders[0].price, null);
    assert.equal(travelling.orders[0].priceKey, 'freeTransport.priceUnits.NEGOTIABLE');
});

test('История свободного транспорта сохраняет каждый запрос, включая отклонённые', async () => {
    routes.set('/api/my/free-transports', page([transport('old', { status: 'COMPLETED', active: false })]));
    routes.set('/api/my/free-transport-requests', page([
        { id: 'done', freeTransportId: 'old', client, status: 'COMPLETED' },
        { id: 'rejected', freeTransportId: 'old', client, status: 'REJECTED' },
        { id: 'closed', freeTransportId: 'old', client, status: 'CLOSED' }
    ]));
    const { orders, publications } = await loadOrders(driver, 'driver', 'history');
    assert.equal(orders.length, 3);
    assert.equal(publications.length, 1);
    assert.deepEqual(orders.map(record => record.statusKey), [
        'status.freeTransportRequest.COMPLETED', 'status.freeTransportRequest.REJECTED', 'status.freeTransportRequest.CLOSED'
    ]);
});

test('Цена посылки требует ответа, подтверждённая поездка сохраняет согласованную цену', async () => {
    routes.set('/api/my/parcel-requests', page([{ id: 'parcel', tripId: 'trip', status: 'PRICE_OFFERED', price: 120, description: 'Документы' }]));
    routes.set('/api/my/passenger-requests', page([{ id: 'passenger', tripId: 'trip', status: 'CONFIRMED', agreedPrice: 350 }]));
    routes.set('/api/trips/trip', publication('trip', { driver, vehicle: driver.vehicle, status: 'PUBLISHED', pricePerPassenger: 500 }));
    const { orders } = await loadOrders(client, 'client');
    assert.equal(orders[0].group, 'attention');
    assert.equal(orders[0].price, 120);
    assert.equal(orders[0].href, '/details.html?type=trip&id=trip&from=my');
    assert.equal(orders[1].price, 350);
    assert.equal(calls.filter(url => url.pathname === '/api/trips/trip').length, 1);
});

test('Входящие пассажиры и посылки водителя объединены в одну карточку поездки', async () => {
    routes.set('/api/my/trips', page([publication('trip', { driver, vehicle: driver.vehicle, status: 'PUBLISHED', pricePerPassenger: 500 })]));
    routes.set('/api/trips/trip/passenger-requests', page([{ status: 'PENDING' }, { status: 'CONFIRMED' }]));
    routes.set('/api/trips/trip/parcel-requests', page([{ status: 'WAITING_PRICE' }, { status: 'PRICE_OFFERED' }]));
    const { orders } = await loadOrders(driver, 'driver');
    assert.equal(orders.length, 1);
    assert.equal(orders[0].requestCount, 2);
    assert.equal(orders[0].confirmedCount, 1);
    assert.equal(orders[0].group, 'attention');
    assert.equal(orders[0].priceKey, 'my.pricePerPassenger');
});

test('Аккаунт без машины не отправляет водительские запросы даже с сохранённым режимом', async () => {
    await loadOrders(client, 'driver');
    assert.ok(calls.some(url => url.pathname === '/api/my/cargo-requests'));
    assert.ok(!calls.some(url => ['/api/my/trips', '/api/my/cargo-offers', '/api/my/free-transports'].includes(url.pathname)));
});

test('Загрузка не теряет объявления после первой страницы', async () => {
    const publications = Array.from({ length: 51 }, (_, index) => publication(`cargo${index}`, { client }));
    routes.set('/api/my/cargo-requests', params => ({
        items: publications.slice(Number(params.get('page')) * 50, (Number(params.get('page')) + 1) * 50), totalElements: publications.length
    }));
    for (const record of publications) routes.set(`/api/cargo-requests/${record.id}/offers`, page([]));
    const result = await loadOrders(client, 'client');
    assert.equal(result.publications.length, 51);
    assert.equal(result.orders.length, 0);
    assert.equal(calls.filter(url => url.pathname === '/api/my/cargo-requests').length, 2);
});

test('Ошибка одного источника не выглядит как пустой список заказов', async () => {
    routes.set('/api/my/cargo-requests', () => { throw new Error('offline'); });
    await assert.rejects(loadOrders(client, 'client'), error => error.code === 'network_error');
});

test('Будущие отзывы выключены до подключения адаптера; действующие типы доступны', async () => {
    const { supportsReview } = await import('../../src/main/resources/static/js/reviews.js');
    const { reviewIntegrations } = await import('../../src/main/resources/static/js/review-integrations.js');
    for (const type of ['passenger', 'parcel', 'cargo']) assert.equal(supportsReview(type), true);
    for (const type of ['parcelOffer', 'rideOffer', 'freeTransportRequest']) {
        assert.equal(reviewIntegrations[type], null);
        assert.equal(supportsReview(type), false);
    }
    try {
        reviewIntegrations.parcelOffer = { loadReview: async () => ({ canReview: false }) };
        assert.equal(supportsReview('parcelOffer'), false);
        reviewIntegrations.parcelOffer.createReview = async () => ({ rating: 5 });
        assert.equal(supportsReview('parcelOffer'), true);
        assert.equal(calls.length, 0);
    } finally {
        reviewIntegrations.parcelOffer = null;
    }
});
