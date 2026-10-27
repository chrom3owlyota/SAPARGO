import { h, avatar, routeTitle, dateTimeEl, moneyEl, statusBadge, normalizePhone, isValidPhone, todayKey,
    renderState, runBusy, clearFieldErrors, showFieldErrors, handleFormError, notify } from './ui.js';
import { translate } from './i18n.js';
import { getPlace, bindPlaceInput } from './place-input.js';
import { showSavedPlace, showSavedRoute } from './map.js';
import { services, loadAllPages } from './services.js';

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

export async function renderFreeTransportDetails(item, context) {
    const { account, actionButton } = context;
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
    if (author && (item.active || item.status === 'BOOKED')) actions.append(actionButton('freeTransport.withdraw', 'danger', () => services.withdrawFreeTransport(item.id),
        { confirmKey: 'freeTransport.withdrawConfirm', successKey: 'freeTransport.withdrawn', block: true }));
    const driver = panel('freeTransport.driver', h('div', { class: 'details-person' }, avatar(item.driver.name),
        h('a', { href: `/user.html?id=${item.driver.id}`, text: item.driver.name })));
    const requests = panel(author ? 'freeTransport.requests.incoming' : 'freeTransport.requests.title');
    main.append(requests);
    await loadRequestPanel(requests, item, context);
    return [main, h('aside', { class: 'details-aside' }, actions, driver)];
}

export function collectFreeTransportRequest(form, transport) {
    const date = form.elements.date.value;
    const description = form.elements.description.value.trim();
    const comment = form.elements.comment.value.trim();
    const errors = {};
    if (!date) errors.date = 'required';
    else if (date < todayKey()) errors.date = 'date_not_past';
    else {
        const start = Date.parse(`${date}T00:00:00+06:00`);
        const end = start + 24 * 60 * 60 * 1000;
        if (!Number.isFinite(start)) errors.date = 'invalid';
        else if (Date.parse(transport.availableFrom) >= end || Date.parse(transport.availableUntil) <= start) {
            errors.date = 'outside_availability';
        }
    }
    if (!description) errors.description = 'required';
    else if (description.length > 1000) errors.description = 'too_long';
    if (comment.length > 1000) errors.comment = 'too_long';
    return { errors, body: { date, description, comment: comment || null } };
}

function requestForm(transport, { requestPhone, reload }) {
    const field = (name, control) => h('div', { class: 'sg-field' },
        h('label', { class: 'sg-label', for: `free-request-${name}`, i18n: `freeTransport.requests.${name}` }), control);
    const control = (name, tag, attributes = {}) => h(tag, {
        class: tag === 'textarea' ? 'sg-textarea' : 'sg-input', id: `free-request-${name}`, name,
        dataset: { keep: `free-request-${name}` }, ...attributes
    });
    const endDate = new Date(Date.parse(transport.availableUntil) + 6 * 60 * 60 * 1000 - 1).toISOString().slice(0, 10);
    const form = h('form', { class: 'free-transport-request-form', novalidate: true },
        field('date', control('date', 'input', { type: 'date', required: true,
            min: [todayKey(), transport.availableFrom.slice(0, 10)].sort().at(-1), max: endDate })),
        field('description', control('description', 'textarea', { required: true, maxlength: 1000, rows: 3 })),
        field('comment', control('comment', 'textarea', { maxlength: 1000, rows: 2 })),
        h('p', { class: 'sg-hint', i18n: 'freeTransport.requests.textLimit' }),
        h('button', { type: 'submit', class: 'sg-btn sg-btn--primary', i18n: 'freeTransport.requests.send' }));
    form.addEventListener('submit', async event => {
        event.preventDefault();
        clearFieldErrors(form);
        const { errors, body } = collectFreeTransportRequest(form, transport);
        if (showFieldErrors(form, errors)) return;
        await runBusy(form.querySelector('[type="submit"]'), async () => {
            try {
                if (!(await requestPhone())) return;
                await services.sendFreeTransportRequest(transport.id, body);
                notify('freeTransport.requests.sent');
                await reload();
            } catch (error) {
                handleFormError(form, error);
            }
        });
    });
    return form;
}

function requestCard(request, transport, { account, actionButton, contactsButton }) {
    const driver = account.id === transport.driver.id;
    const actions = h('div', { class: 'free-transport-request-actions' });
    const action = (name, variant) => actionButton(`freeTransport.requests.${name}`, variant,
        () => services[`${name}FreeTransportRequest`](request.id),
        { confirmKey: `freeTransport.requests.${name}Confirm`, successKey: 'freeTransport.requests.updated' });
    if (driver && request.status === 'PENDING') actions.append(action('accept', 'primary'), action('reject', 'outline'));
    if (['PENDING', 'ACCEPTED'].includes(request.status)) actions.append(action('cancel', 'danger'));
    if (driver && request.status === 'ACCEPTED') actions.append(action('complete', 'primary'));
    if (['ACCEPTED', 'COMPLETED'].includes(request.status)) {
        actions.append(contactsButton(() => services.freeTransportRequestContacts(request.id)));
    }
    return h('article', { class: 'free-transport-request', id: `request-${request.id}` },
        h('div', { class: 'free-transport-request-head' },
            h('a', { href: `/user.html?id=${request.client.id}`, text: request.client.name }),
            statusBadge('freeTransportRequest', request.status)),
        h('p', {}, dateTimeEl(`${request.date}T12:00:00+06:00`, 'date')),
        h('p', { class: 'details-comment', text: request.description }),
        request.comment ? h('p', { class: 'details-comment sg-muted', text: request.comment }) : null,
        request.status === 'ACCEPTED' ? h('p', { class: 'sg-hint', i18n: 'freeTransport.requests.acceptedHint' }) : null,
        actions);
}

async function loadRequestPanel(panel, transport, context) {
    const { account, loginHref } = context;
    const content = h('div');
    panel.append(content);
    if (!account) {
        content.append(h('p', { class: 'details-hint', i18n: 'freeTransport.requests.loginHint' }),
            h('a', { class: 'sg-btn sg-btn--primary', href: loginHref, i18n: 'nav.login' }));
        return;
    }
    renderState(content, 'loading');
    try {
        const driver = account.id === transport.driver.id;
        const result = await loadAllPages(params => driver
            ? services.freeTransportRequests(transport.id, params)
            : services.myFreeTransportRequests({ ...params, freeTransportId: transport.id }));
        content.replaceChildren(...result.items.map(request => requestCard(request, transport, context)));
        if (!result.items.length) content.append(h('p', { class: 'details-hint', i18n: 'freeTransport.requests.empty' }));
        const active = result.items.some(request => ['PENDING', 'ACCEPTED'].includes(request.status));
        if (!driver && transport.active && !active && account.roles.includes('CLIENT')) {
            content.append(context.canRequest === false && context.rolePrompt
                ? context.rolePrompt() : requestForm(transport, context));
        }
        translate(content);
    } catch {
        renderState(content, 'error', { onRetry: () => {
            content.remove();
            return loadRequestPanel(panel, transport, context);
        } });
    }
}

export function freeTransportRequestMyRow(request, transport, account) {
    const other = account.id === transport.driver.id ? request.client : transport.driver;
    return h('article', { class: 'sg-card my-row' },
        h('div', { class: 'my-row__status' }, statusBadge('freeTransportRequest', request.status),
            h('span', { class: 'sg-muted', i18n: 'freeTransport.requests.title' })),
        h('div', { class: 'my-row__main' }, locationTitle(transport, 'h3', 'sg-route sg-route--sm'),
            h('p', {}, dateTimeEl(`${request.date}T12:00:00+06:00`, 'date'), ' · ', other.name),
            h('p', { class: 'my-row__description', text: request.description })),
        h('div', { class: 'my-row__price' }, priceLabel(transport)),
        h('a', { class: 'sg-btn sg-btn--outline sg-btn--sm my-row__open',
            href: `/details.html?type=free-transport&id=${transport.id}#request-${request.id}`, i18n: 'my.open' }));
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
