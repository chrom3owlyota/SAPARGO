const { test, before } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

let collect, search, query, collectRequest;
before(async () => {
    globalThis.document = new EventTarget();
    const module = await import('../../src/main/resources/static/js/free-transport.js');
    collect = module.collectFreeTransport;
    collectRequest = module.collectFreeTransportRequest;
    search = module.collectFreeTransportSearch;
    query = module.freeTransportQuery;
});

const from = { label: 'Бишкек', localityName: 'Бишкек', localityKey: 'kg:bishkek', latitude: 42.87, longitude: 74.59 };
const to = { ...from, label: 'Нарын', localityName: 'Нарын', localityKey: 'kg:naryn' };
const account = { phone: '+996700123456' };
function form(overrides = {}) {
    const values = { mode: 'ROUTE', availableFrom: '2099-10-21T10:00', availableUntil: '2099-10-21T18:00', conditions: 'Помогу с погрузкой', priceUnit: 'PER_TRIP', price: '1000', phone: '', freeMode: '', date: '', vehicleType: '', ...overrides };
    const elements = Object.fromEntries(Object.entries(values).map(([name, value]) => [name, { value }]));
    elements.from = { value: from.label, place: from };
    elements.to = { value: to.label, place: to };
    elements.area = { value: from.label, place: from };
    return { elements };
}

test('Маршрут отправляется с часовым поясом Бишкека и без скрытого района', () => {
    const result = collect(form(), account);
    assert.deepEqual(result.errors, []);
    assert.deepEqual(result.body, { mode: 'ROUTE', from, to, area: null, availableFrom: '2099-10-21T10:00:00+06:00', availableUntil: '2099-10-21T18:00:00+06:00', conditions: 'Помогу с погрузкой', priceUnit: 'PER_TRIP', price: '1000' });
});

test('Район с договорной ценой не отправляет старый маршрут и сумму', () => {
    const { body, errors } = collect(form({ mode: 'AREA', priceUnit: 'NEGOTIABLE' }), account);
    assert.deepEqual(errors, []);
    assert.equal(body.from, null);
    assert.equal(body.to, null);
    assert.deepEqual(body.area, from);
    assert.equal(body.price, null);
});

test('Начавшийся период разрешён, истёкший и обратный запрещены', () => {
    assert.deepEqual(collect(form({ availableFrom: '2020-01-01T10:00' }), account).errors, []);
    assert.deepEqual(collect(form({ availableUntil: '2099-10-21T10:00' }), account).errors, [['availableUntil', 'period_order']]);
    assert.deepEqual(collect(form({ availableFrom: '2020-01-01T10:00', availableUntil: '2020-01-01T18:00' }), account).errors, [['availableUntil', 'must_be_future']]);
    assert.deepEqual(collect(form({ availableFrom: '', availableUntil: '' }), account).errors, [['availableFrom', 'required'], ['availableUntil', 'required']]);
});

test('Текст места без выбора из результатов не принимается', () => {
    const input = form();
    input.elements.from.value = 'Другой адрес';
    assert.deepEqual(collect(input, account).errors, [['from', 'choose_place']]);
    input.elements.mode.value = 'AREA';
    input.elements.area.value = '';
    assert.deepEqual(collect(input, account).errors, [['area', 'required']]);
});

test('Проверяются точность, предел и обязательность фиксированной цены', () => {
    for (const price of ['0', '0.01', '9999999999.99']) assert.deepEqual(collect(form({ price }), account).errors, []);
    for (const price of ['-1', '1.001', '10000000000', '1e3', 'abc']) {
        assert.deepEqual(collect(form({ price }), account).errors, [['price', 'invalid_money']]);
    }
    assert.deepEqual(collect(form({ price: '' }), account).errors, [['price', 'required']]);
    assert.deepEqual(collect(form({ price: '', priceUnit: 'NEGOTIABLE' }), account).errors, []);
});

test('Телефон требуется только при его отсутствии в аккаунте', () => {
    assert.deepEqual(collect(form(), {}).errors, [['phone', 'required']]);
    assert.deepEqual(collect(form({ phone: '123' }), {}).errors, [['phone', 'invalid_phone']]);
    assert.deepEqual(collect(form({ phone: '+996 700 123 456' }), {}).errors, []);
});

test('Условия необязательны и ограничены тысячей символов', () => {
    assert.equal(collect(form({ conditions: '  ' }), account).body.conditions, null);
    assert.deepEqual(collect(form({ conditions: 'я'.repeat(1000) }), account).errors, []);
    assert.deepEqual(collect(form({ conditions: 'я'.repeat(1001) }), account).errors, [['conditions', 'invalid_length']]);
});

test('Поиск по району не отправляет скрытый маршрут', () => {
    const { filters, errors } = search(form({ freeMode: 'AREA', vehicleType: 'PORTER', date: '2099-10-22' }));
    assert.deepEqual(errors, []);
    assert.deepEqual(query(filters), { mode: 'AREA', fromLocalityKey: undefined, toLocalityKey: undefined, areaLocalityKey: from.localityKey, date: '2099-10-22', vehicleType: 'PORTER' });
});

test('Поиск допускает только тип автомобиля или одну точку', () => {
    const input = form({ vehicleType: 'TRUCK' });
    for (const key of ['from', 'to', 'area']) input.elements[key] = { value: '', place: null };
    assert.deepEqual(search(input).errors, []);
    assert.equal(query(search(input).filters).vehicleType, 'TRUCK');
    input.elements.from = { value: from.label, place: from };
    assert.deepEqual(search(input).errors, []);
    assert.equal(query(search(input).filters).fromLocalityKey, from.localityKey);
    assert.equal(query(search(input).filters).areaLocalityKey, undefined);
});

test('Новые подписи доступны на обоих языках без русского fallback', () => {
    const load = language => JSON.parse(fs.readFileSync(path.join(__dirname, `../../src/main/resources/static/i18n/${language}.json`), 'utf8'));
    const ru = load('ru'), ky = load('kg');
    function keys(value, prefix = '') {
        return Object.entries(value).flatMap(([key, child]) => typeof child === 'object' ? keys(child, prefix + key + '.') : [prefix + key]);
    }
    assert.deepEqual(keys(ru.freeTransport), keys(ky.freeTransport));
    for (const dictionary of [ru, ky]) {
        assert.ok(dictionary.feed.titles.freeTransport);
        assert.ok(dictionary.feed.empty.publish['free-transport']);
        assert.ok(dictionary.create['free-transport'].success);
        assert.ok(dictionary.status.freeTransport.EXPIRED);
        assert.ok(dictionary.fieldErrors.period_order);
    }
});

function requestForm(values = {}) {
    return { elements: Object.fromEntries(Object.entries({ date: '2099-10-21', description: ' Стол ', comment: ' ', ...values })
        .map(([name, value]) => [name, { value }])) };
}
const availability = { availableFrom: '2099-10-21T10:00:00+06:00', availableUntil: '2099-10-23T00:00:00+06:00' };
test('Запрос: дата пересекает период, полночь окончания не входит в него', () => {
    for (const date of ['2099-10-21', '2099-10-22']) assert.deepEqual(collectRequest(requestForm({ date }), availability).errors, {});
    for (const date of ['2099-10-20', '2099-10-23']) assert.deepEqual(collectRequest(requestForm({ date }), availability).errors, { date: 'outside_availability' });
    assert.deepEqual(collectRequest(requestForm({ date: '2020-01-01' }), availability).errors, { date: 'date_not_past' });
    assert.deepEqual(collectRequest(requestForm({ date: '' }), availability).errors, { date: 'required' });
});
test('Запрос: описание обязательно, комментарий необязателен, оба ограничены', () => {
    assert.deepEqual(collectRequest(requestForm(), availability).body, { date: '2099-10-21', description: 'Стол', comment: null });
    assert.deepEqual(collectRequest(requestForm({ description: ' ' }), availability).errors, { description: 'required' });
    for (const field of ['description', 'comment']) {
        assert.deepEqual(collectRequest(requestForm({ [field]: 'я'.repeat(1000) }), availability).errors, {});
        assert.deepEqual(collectRequest(requestForm({ [field]: 'я'.repeat(1001) }), availability).errors, { [field]: 'too_long' });
    }
});
