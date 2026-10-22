import { h, avatar, routeTitle, dateTimeEl, moneyEl, statusBadge, normalizePhone, isValidPhone, todayKey } from './ui.js';
import { getPlace, bindPlaceInput } from './place-input.js';
import { showSavedPlace, showSavedRoute } from './map.js';
import { services } from './services.js';

const formMaps = new WeakMap();
const toBishkekDateTime = value => value ? `${value.length === 16 ? value + ':00' : value}+06:00` : '';
const isValidPrice = value => /^\d{1,10}(\.\d{1,2})?$/.test(value);

export function syncFreeTransportForm(form) {
    const area = form.elements.mode.value === 'AREA';
    form.querySelector('[data-free-route]').hidden = area;
    form.querySelector('[data-free-area]').hidden = !area;
    const negotiable = form.elements.priceUnit.value === 'NEGOTIABLE';
    form.querySelector('[data-free-price]').hidden = negotiable;
    form.elements.price.disabled = negotiable;
    form.elements.price.required = !negotiable;
}

export function bindFreeTransportForm(form, onChange) {
    bindPlaceInput(form.elements.area, { onChange });
    syncFreeTransportForm(form);
}

export function collectFreeTransport(form, account) {
    const errors = [];
    const invalid = (field, code) => errors.push([field, code]);
    const mode = form.elements.mode.value;
    const points = { from: null, to: null, area: null };
    if (!['ROUTE', 'AREA'].includes(mode)) invalid('mode', 'required');
    for (const name of mode === 'AREA' ? ['area'] : ['from', 'to']) {
        const input = form.elements[name];
        points[name] = getPlace(input);
        if (!input.value.trim()) invalid(name, 'required');
        else if (!points[name]) invalid(name, 'choose_place');
    }
    const availableFrom = toBishkekDateTime(form.elements.availableFrom.value);
    const availableUntil = toBishkekDateTime(form.elements.availableUntil.value);
    const startTimestamp = Date.parse(availableFrom);
    const endTimestamp = Date.parse(availableUntil);
    if (!Number.isFinite(startTimestamp)) invalid('availableFrom', 'required');
    if (!Number.isFinite(endTimestamp)) invalid('availableUntil', 'required');
    else if (endTimestamp <= Date.now()) invalid('availableUntil', 'must_be_future');
    else if (endTimestamp <= startTimestamp) invalid('availableUntil', 'period_order');
    const priceUnit = form.elements.priceUnit.value;
    const price = priceUnit === 'NEGOTIABLE' ? null : form.elements.price.value.trim();
    if (!['PER_TRIP', 'PER_HOUR', 'NEGOTIABLE'].includes(priceUnit)) invalid('priceUnit', 'required');
    if (price !== null && !isValidPrice(price)) invalid('price', price ? 'invalid_money' : 'required');
    const conditions = form.elements.conditions.value.trim();
    if (conditions.length > 1000) invalid('conditions', 'invalid_length');
    if (!account.phone) {
        const phone = normalizePhone(form.elements.phone.value);
        if (!phone) invalid('phone', 'required');
        else if (!isValidPhone(phone)) invalid('phone', 'invalid_phone');
    }
    return { errors, body: { mode, ...points, availableFrom, availableUntil, conditions: conditions || null, priceUnit, price } };
}

export function renderFreeTransportMap(form) {
    const container = form.querySelector('.create-map');
    const areaMode = form.elements.mode.value === 'AREA';
    const area = areaMode ? getPlace(form.elements.area) : null;
    const from = areaMode ? null : getPlace(form.elements.from);
    const to = areaMode ? null : getPlace(form.elements.to);
    const signature = JSON.stringify([areaMode, from, to, area, document.documentElement.lang]);
    const previous = formMaps.get(form);
    if (previous?.signature === signature) return;
    previous?.destroy?.();
    let destroy;
    if (area) destroy = showSavedPlace(container, area);
    else if (from && to) destroy = showSavedRoute(container, from, to);
    else container.replaceChildren(h('p', { class: 'sg-muted', i18n: areaMode ? 'freeTransport.chooseArea' : 'map.choosePoints' }));
    formMaps.set(form, { signature, destroy });
}

function locationTitle(item, tag = 'h3', className = 'sg-route') {
    return item.mode === 'AREA'
        ? h(tag, { class: className, text: item.area?.label || '' })
        : routeTitle(item.from, item.to, tag, className);
}

function priceLabel(item) {
    if (item.priceUnit === 'NEGOTIABLE') return h('span', { i18n: 'freeTransport.priceUnits.NEGOTIABLE' });
    if (item.price === null || item.price === undefined || !isValidPrice(String(item.price))) {
        return h('span', { class: 'sg-muted', i18n: 'freeTransport.noPrice' });
    }
    return h('span', {}, moneyEl(item.price), ' ', h('span', { i18n: `freeTransport.priceSuffix.${item.priceUnit}` }));
}

function period(item) {
    return h('ul', { class: 'sg-meta free-transport-period' },
        ...['availableFrom', 'availableUntil'].map(key => h('li', {},
            h('span', { i18n: `freeTransport.${key}` }), ': ',
            item[key] ? dateTimeEl(item[key]) : h('span', { i18n: 'create.preview.noDate' }))));
}

function vehicleLabel(vehicle) {
    return h('span', {}, h('span', { i18n: `vehicleType.${vehicle.type}` }), ` · ${vehicle.brand} ${vehicle.model}, ${vehicle.color}`);
}

function stateBadge(item) {
    return statusBadge('freeTransport', item.status === 'OPEN' && !item.active ? 'EXPIRED' : item.status);
}

export function renderFreeTransportPreview(container, form, account) {
    syncFreeTransportForm(form);
    const item = {
        mode: form.elements.mode.value,
        from: { label: form.elements.from.value || '…' }, to: { label: form.elements.to.value || '…' },
        area: { label: form.elements.area.value || '…' },
        availableFrom: toBishkekDateTime(form.elements.availableFrom.value),
        availableUntil: toBishkekDateTime(form.elements.availableUntil.value),
        priceUnit: form.elements.priceUnit.value, price: form.elements.price.value
    };
    container.replaceChildren(
        h('div', { class: 'create-preview__top' }, h('span', { class: 'sg-chip', i18n: 'freeTransport.title' })),
        h('p', { class: 'sg-muted', i18n: `freeTransport.modes.${item.mode}` }),
        locationTitle(item), period(item),
        account.vehicle ? h('p', {}, vehicleLabel(account.vehicle)) : null,
        h('div', { class: 'create-preview__person' }, avatar(account.name), h('span', { text: account.name })),
        h('div', { class: 'create-preview__footer' }, priceLabel(item)));
    const vehicle = form.querySelector('[data-free-vehicle]');
    vehicle.replaceChildren(account.vehicle ? vehicleLabel(account.vehicle) : null);
}

export function freeTransportCard(item) {
    return h('article', { class: 'sg-card feed-card' },
        h('div', { class: 'feed-card__top' }, h('span', { class: 'sg-chip', i18n: 'freeTransport.title' }),
            h('span', { class: 'sg-muted', i18n: `freeTransport.modes.${item.mode}` })),
        locationTitle(item), period(item),
        h('p', {}, vehicleLabel(item.vehicle)),
        h('div', { class: 'feed-card__person' }, avatar(item.driver.name), h('span', { text: item.driver.name })),
        h('div', { class: 'feed-card__footer' }, h('strong', { class: 'feed-card__price' }, priceLabel(item)),
            h('a', { class: 'sg-btn sg-btn--outline sg-btn--sm', href: `/details.html?type=free-transport&id=${item.id}`, i18n: 'card.details' })));
}

export function freeTransportMyRow(item) {
    return h('article', { class: 'sg-card my-row' },
        h('div', { class: 'my-row__status' }, stateBadge(item), h('span', { class: 'sg-muted', i18n: 'freeTransport.title' })),
        h('div', { class: 'my-row__main' }, locationTitle(item, 'h3', 'sg-route sg-route--sm'), period(item)),
        h('div', { class: 'my-row__price' }, priceLabel(item)),
        h('a', { class: 'sg-btn sg-btn--outline sg-btn--sm my-row__open', href: `/details.html?type=free-transport&id=${item.id}`, i18n: 'my.open' }));
}

export function renderFreeTransportDetails(item, { account, actionButton }) {
    const author = account?.id === item.driver.id;
    const info = (key, value) => h('div', { class: 'details-info__row' }, h('dt', { i18n: key }), h('dd', {}, value));
    const panel = (key, ...children) => h('section', { class: 'sg-card details-panel' }, h('h2', { class: 'details-panel__title', i18n: key }), ...children);
    const map = h('div', { class: 'details-map' });
    map.routePoints = { from: item.from, to: item.to, area: item.area };
    const main = h('div', { class: 'details-main' },
        h('article', { class: 'sg-card details-card' },
            h('div', { class: 'details-head' },
                h('div', { class: 'details-head__chips' }, h('span', { class: 'sg-chip', i18n: 'freeTransport.title' }), stateBadge(item),
                    author ? h('span', { class: 'sg-chip', i18n: 'details.yours' }) : null),
                locationTitle(item, 'h1', 'sg-route details-head__route'),
                h('p', { class: 'sg-muted', i18n: `freeTransport.modes.${item.mode}` }), period(item)),
            map,
            h('dl', { class: 'details-info' },
                info('freeTransport.vehicle', vehicleLabel(item.vehicle)),
                info('vehicle.fields.passengerCapacity', String(item.vehicle.passengerCapacity)),
                item.vehicle.loadCapacityKg != null ? info('vehicle.fields.loadCapacityKg', String(item.vehicle.loadCapacityKg)) : null,
                item.vehicle.bodyType ? info('vehicle.fields.bodyType', h('span', { i18n: `bodyType.${item.vehicle.bodyType}` })) : null,
                info('freeTransport.price', priceLabel(item)))),
        item.conditions ? panel('freeTransport.conditions', h('p', { class: 'details-comment', text: item.conditions })) : null);
    const actions = panel('freeTransport.state', h('p', { class: 'details-hint', i18n: item.active ? 'freeTransport.activeHint' : 'freeTransport.closedHint' }));
    if (author && item.active) actions.append(actionButton('freeTransport.withdraw', 'danger', () => services.withdrawFreeTransport(item.id),
        { confirmKey: 'freeTransport.withdrawConfirm', successKey: 'freeTransport.withdrawn', block: true }));
    const driver = panel('freeTransport.driver', h('div', { class: 'details-person' }, avatar(item.driver.name), h('strong', { text: item.driver.name })));
    return [main, h('aside', { class: 'details-aside' }, actions, driver)];
}

export function syncFreeTransportSearch(form, enabled) {
    const area = enabled && form.elements.freeMode.value === 'AREA';
    form.classList.toggle('feed-search--free', enabled);
    form.elements.freeMode.closest('.sg-field').hidden = !enabled;
    form.elements.area.closest('.sg-field').hidden = !area;
    form.elements.from.closest('.sg-field').hidden = area;
    form.elements.to.closest('.sg-field').hidden = area;
    form.querySelector('#search-swap').hidden = area;
}

export function collectFreeTransportSearch(form) {
    const errors = [];
    const freeMode = form.elements.freeMode.value;
    const filters = { freeMode, from: null, to: null, area: null, date: form.elements.date.value, vehicleType: form.elements.vehicleType.value };
    for (const name of freeMode === 'AREA' ? ['area'] : ['from', 'to']) {
        filters[name] = getPlace(form.elements[name]);
        if (form.elements[name].value.trim() && !filters[name]) errors.push([name, 'choose_place']);
    }
    if (filters.date && filters.date < todayKey()) errors.push(['date', 'must_be_future']);
    return { errors, filters };
}

export function freeTransportQuery(filters = {}) {
    const area = filters.freeMode === 'AREA';
    return {
        mode: filters.freeMode || undefined,
        fromLocalityKey: area ? undefined : filters.from?.localityKey,
        toLocalityKey: area ? undefined : filters.to?.localityKey,
        areaLocalityKey: area ? filters.area?.localityKey : undefined,
        date: filters.date, vehicleType: filters.vehicleType
    };
}
