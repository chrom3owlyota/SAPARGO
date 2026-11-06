import { readFile } from 'node:fs/promises';

const base = new URL(process.argv[2] || 'http://localhost:8080');
if (base.protocol !== 'http:' || !['localhost', '127.0.0.1', '[::1]'].includes(base.hostname)) {
    throw new Error('Укажите адрес локального приложения, например http://localhost:8080.');
}

async function session(email, password) {
    const cookies = new Map();
    async function call(path, method = 'GET', data) {
        const headers = { Accept: 'application/json' };
        if (method !== 'GET') {
            const csrf = await call('/api/csrf');
            headers[csrf.headerName] = csrf.token;
        }
        headers.Cookie = [...cookies].map(([key, value]) => key + '=' + value).join('; ');
        let body = data;
        if (data && !(data instanceof URLSearchParams) && !(data instanceof FormData)) {
            body = JSON.stringify(data);
            headers['Content-Type'] = 'application/json';
        }
        const response = await fetch(new URL(path, base.origin), { method, headers, body, redirect: 'error' });
        for (const cookie of response.headers.getSetCookie()) {
            const pair = cookie.split(';')[0];
            const split = pair.indexOf('=');
            cookies.set(pair.slice(0, split), pair.slice(split + 1));
        }
        if (!response.ok) throw new Error(method + ' ' + path + ' (' + response.status + ') ' + await response.text());
        return response.status === 204 ? null : response.json();
    }
    await call('/api/auth/login', 'POST', new URLSearchParams({ email, password }));
    return call;
}

async function items(call, path) {
    const rows = [];
    for (let page = 0; ; page++) {
        const separator = path.includes('?') ? '&' : '?';
        const data = await call(path + separator + 'size=50&page=' + page);
        rows.push(...data.items);
        if (!data.items.length || rows.length >= data.totalElements) return rows;
    }
}

const from = { label: 'Бишкек', localityName: 'Бишкек', localityKey: 'kg:bishkek', latitude: 42.8746, longitude: 74.5698 };
const to = { label: 'Токмок', localityName: 'Токмок', localityKey: 'kg:tokmok', latitude: 42.8419, longitude: 75.3015 };
async function demoTrip(driver, trips, comment, days, price) {
    const found = trips.find(trip => trip.comment === comment && trip.acceptingRequests);
    if (found) return found;
    return driver('/api/trips', 'POST', {
        from, to, comment, offeredSeats: 3, allowsParcels: false, allowsBaggage: true, pricePerPassenger: price,
        departureAt: new Date(Date.now() + days * 86400000 + 6 * 3600000).toISOString().slice(0, 19) + '+06:00',
    });
}

async function prepare() {
    const driver = await session('driver1@demo.test', process.env.DEMO_DRIVER_PASSWORD || 'qwer');
    const client = await session('client1@demo.test', process.env.DEMO_CLIENT_PASSWORD || 'qwer');
    const trips = await items(driver, '/api/my/trips?scope=active');
    const plain = await demoTrip(driver, trips, 'Демо: поездка с заказом пассажира', 7, 650);
    const promoted = await demoTrip(driver, trips, 'Демо: поездка для продвижения', 14, 700);

    let order = (await items(client, '/api/my/passenger-requests')).find(entry =>
        entry.tripId === plain.id && ['PENDING', 'CONFIRMED'].includes(entry.status));
    if (!order) order = await client('/api/trips/' + plain.id + '/passenger-requests', 'POST');
    if (order.status === 'PENDING') await driver('/api/passenger-requests/' + order.id + '/confirm', 'POST');

    const description = 'Демо: в заказе указано 650 сом, при посадке попросили 800.';
    let complaint = (await items(client, '/api/complaints')).find(entry =>
        entry.orderType === 'PASSENGER' && entry.orderId === order.id && entry.description === description);
    if (!complaint) {
        const payload = new FormData();
        payload.append('complaint', new Blob([JSON.stringify({
            orderType: 'PASSENGER', orderId: order.id, reason: 'PAYMENT', description,
        })], { type: 'application/json' }));
        const image = await readFile(new URL('./demo-order.png', import.meta.url));
        payload.append('files', new Blob([image], { type: 'image/png' }), 'demo-order.png');
        complaint = await client('/api/complaints', 'POST', payload);
    }

    const path = '/api/promotions/listings/TRIP/' + promoted.id;
    let boost = (await driver(path)).requests.find(entry =>
        entry.kind === 'BOOST' && ['AWAITING_PAYMENT', 'AWAITING_ACTIVATION', 'ACTIVE'].includes(entry.status));
    if (!boost) {
        const tariff = (await driver('/api/promotions/tariffs')).find(item => item.kind === 'BOOST');
        boost = await driver(path, 'POST', { kind: 'BOOST', expectedPrice: tariff.price });
    }
    if (boost.status === 'AWAITING_PAYMENT') boost = await driver('/api/promotions/' + boost.id + '/demo-payment', 'POST');
    console.log('Жалоба:', complaint.status, base.origin + '/admin.html?tab=complaints&id=' + complaint.id);
    console.log('Продвижение:', boost.status, base.origin + '/admin.html?tab=promotions');
    console.log('Поездка за 700 сом:', base.origin + '/details.html?type=trip&id=' + promoted.id);
    console.log('Сравнить поездки:', base.origin + '/?view=search&mode=passenger&fromKey=kg%3Abishkek&fromName=Бишкек&toKey=kg%3Atokmok&toName=Токмок');
}

prepare().catch(error => { console.error(error.message); process.exitCode = 1; });
