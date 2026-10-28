import { services, loadAllPages } from './services.js';
import { h, avatar, dateTimeEl, moneyEl, formatNumber, renderState } from './ui.js';
import { appIcon } from './icons.js';
import { translate } from './i18n.js';
import { reviewWidget, mountReviews, supportsReview } from './reviews.js';

const renders = new WeakMap();
const groups = ['attention', 'agreed', 'waiting', 'history'];
const accepted = new Set(['ACCEPTED', 'CONFIRMED']);
const completed = new Set(['COMPLETED', 'CANCELLED']);

const clientPublications = [
    { type: 'cargo', kind: 'cargo', mine: services.myCargo, offers: services.cargoOffers, owner: 'client', scoped: true },
    { type: 'parcel', kind: 'parcelOrder', mine: services.myParcelOrders, offers: services.parcelOffers, owner: 'sender' },
    { type: 'ride', kind: 'ride', mine: services.myRideRequests, offers: services.rideOffers, owner: 'passenger' }
];

const driverOffers = [
    { type: 'cargo', kind: 'offer', mine: services.myCargoOffers, parent: services.getCargo, parentId: 'cargoRequestId', owner: 'client' },
    { type: 'parcel', kind: 'parcelOffer', mine: services.myParcelOffers, parent: services.getParcelOrder, parentId: 'parcelOrderId', owner: 'sender' },
    { type: 'ride', kind: 'offer', mine: services.myRideOffers, parent: services.getRideRequest, parentId: 'rideRequestId', owner: 'passenger' }
];

async function items(loader, params = {}) {
    return (await loadAllPages(loader, params)).items;
}

async function parents(records, idKey, loader) {
    const ids = [...new Set(records.map(record => record[idKey]))];
    return new Map(await Promise.all(ids.map(async id => [id, await loader(id)])));
}

function detailHref(type, id) {
    return `/details.html?type=${type}&id=${encodeURIComponent(id)}&from=my`;
}

function belongsToScope(active, scope) {
    return scope === 'history' ? !active : active;
}

function sortRecords(records) {
    return records.sort((a, b) => groups.indexOf(a.group) - groups.indexOf(b.group)
        || String(b.createdAt || '').localeCompare(String(a.createdAt || '')));
}

function baseRecord(type, parent, scope) {
    return {
        id: `${type}:${parent.id}`,
        type,
        route: parent,
        date: parent.date,
        departureAt: parent.departureAt,
        createdAt: parent.createdAt,
        href: detailHref(type, parent.id),
        group: scope === 'history' ? 'history' : 'waiting',
        statusKey: `status.${type === 'parcel' ? 'parcelOrder' : type}.${parent.status}`,
        price: type === 'ride' ? parent.desiredPrice : parent.budget,
        priceKey: type === 'ride' ? 'orders.desiredPrice' : 'my.budget',
        description: type === 'cargo' ? parent.cargoType : type === 'parcel' ? parent.description : null,
        weightKg: parent.weightKg,
        actionKey: 'my.open',
        publication: false,
        reviews: []
    };
}

function ownerPublication(definition, parent, offers, scope) {
    const chosen = offers.find(offer => offer.status === 'ACCEPTED');
    const pending = offers.filter(offer => offer.status === 'PENDING');
    const selected = parent.status === 'DRIVER_SELECTED';
    const record = baseRecord(definition.type, parent, scope);
    record.publication = true;
    record.hasOrder = scope === 'history' || selected || pending.length > 0;
    if (scope !== 'history') record.group = selected ? 'agreed' : pending.length ? 'attention' : 'waiting';
    record.offerCount = pending.length;
    if (parent.status === 'OPEN' && scope === 'history') record.statusKey = 'orders.expired';
    if (selected || chosen && completed.has(parent.status)) {
        record.price = chosen?.price ?? null;
        record.priceKey = 'my.price';
        record.person = chosen?.driver;
        record.vehicle = chosen?.vehicle;
    }
    if (record.group === 'attention') record.actionKey = 'orders.chooseCarrier';
    if (definition.type === 'cargo' && chosen && parent.status === 'COMPLETED') {
        record.reviews.push({ type: 'cargo', id: parent.id, state: chosen, recipient: chosen.driver });
    } else if (definition.type !== 'cargo' && chosen && scope === 'history') {
        const type = definition.type === 'parcel' ? 'parcelOffer' : 'rideOffer';
        record.reviews.push({ type, id: chosen.id, state: chosen, recipient: chosen.driver });
    }
    return record;
}

async function loadClientPublications(scope) {
    const sets = await Promise.all(clientPublications.map(async definition => {
        let owned = await items(definition.mine, definition.scoped ? { scope } : {});
        if (!definition.scoped) owned = owned.filter(parent => belongsToScope(parent.active || parent.status === 'DRIVER_SELECTED', scope));
        return Promise.all(owned.map(async parent => {
            const offers = await items(params => definition.offers(parent.id, params));
            return ownerPublication(definition, parent, offers, scope);
        }));
    }));
    return sets.flat();
}

async function loadClientTripRequests(scope) {
    const [passengers, parcels] = await Promise.all([
        items(services.myPassengerRequests, { scope }),
        items(services.myParcelRequests, { scope })
    ]);
    const trips = await parents([...passengers, ...parcels], 'tripId', services.getTrip);
    return [
        ...passengers.map(request => ({ request, kind: 'passenger' })),
        ...parcels.map(request => ({ request, kind: 'parcel' }))
    ].map(({ request, kind }) => {
        const trip = trips.get(request.tripId);
        const record = baseRecord('trip', trip, scope);
        record.id = `${kind}-request:${request.id}`;
        record.createdAt = request.createdAt;
        record.type = kind === 'passenger' ? 'trip' : 'parcel';
        record.statusKey = `status.${kind}.${request.status}`;
        record.group = scope === 'history' ? 'history'
            : accepted.has(request.status) ? 'agreed'
                : request.status === 'PRICE_OFFERED' ? 'attention' : 'waiting';
        record.price = kind === 'passenger' ? request.agreedPrice ?? trip.pricePerPassenger : request.price;
        record.priceKey = 'my.price';
        record.description = request.description;
        record.person = trip.driver;
        record.vehicle = trip.vehicle;
        if (request.status === 'PRICE_OFFERED') record.actionKey = 'orders.reviewPrice';
        record.reviews.push({ type: kind, id: request.id, state: request, recipient: trip.driver });
        return record;
    });
}

async function loadDriverOffers(scope) {
    const sets = await Promise.all(driverOffers.map(async definition => {
        const offers = await items(definition.mine, { scope });
        const publications = await parents(offers, definition.parentId, definition.parent);
        return offers.map(offer => {
            const parent = publications.get(offer[definition.parentId]);
            const record = baseRecord(definition.type, parent, scope);
            record.id = `${definition.type}-offer:${offer.id}`;
            record.createdAt = offer.createdAt;
            record.statusKey = `status.${definition.kind}.${offer.status}`;
            record.group = scope === 'history' ? 'history' : offer.status === 'ACCEPTED' ? 'agreed' : 'waiting';
            record.price = offer.price;
            record.priceKey = offer.status === 'ACCEPTED' ? 'my.price' : 'my.offeredPrice';
            record.person = parent[definition.owner];
            if (offer.status === 'ACCEPTED' && completed.has(parent.status)) {
                record.statusKey = `status.${definition.type === 'parcel' ? 'parcelOrder' : definition.type}.${parent.status}`;
            }
            if (definition.type === 'cargo' && offer.status === 'ACCEPTED') {
                record.reviews.push({ type: 'cargo', id: parent.id, state: offer, recipient: parent.client });
            } else if (definition.type !== 'cargo' && scope === 'history') {
                const type = definition.type === 'parcel' ? 'parcelOffer' : 'rideOffer';
                record.reviews.push({ type, id: offer.id, state: offer, recipient: parent[definition.owner] });
            }
            return record;
        });
    }));
    return sets.flat();
}

async function loadDriverTrips(scope) {
    const trips = await items(services.myTrips, { scope });
    return Promise.all(trips.map(async trip => {
        const [passengers, parcels] = await Promise.all([
            items(params => services.tripPassengerRequests(trip.id, params)),
            items(params => services.tripParcelRequests(trip.id, params))
        ]);
        const requests = [...passengers, ...parcels];
        const pending = requests.filter(request => ['PENDING', 'WAITING_PRICE'].includes(request.status));
        const confirmed = requests.filter(request => request.status === 'CONFIRMED');
        const waiting = parcels.filter(request => request.status === 'PRICE_OFFERED');
        const record = baseRecord('trip', trip, scope);
        record.publication = true;
        record.hasOrder = scope === 'history' || pending.length + confirmed.length + waiting.length > 0;
        record.group = scope === 'history' ? 'history' : pending.length ? 'attention' : confirmed.length ? 'agreed' : 'waiting';
        record.requestCount = pending.length;
        record.confirmedCount = confirmed.length;
        record.price = trip.pricePerPassenger;
        record.priceKey = 'my.pricePerPassenger';
        record.vehicle = trip.vehicle;
        if (record.group === 'attention') record.actionKey = 'orders.reviewRequests';
        if (trip.status === 'COMPLETED') {
            record.reviews.push(...passengers.map(state => ({ type: 'passenger', id: state.id, state, recipient: state.passenger })),
                ...parcels.map(state => ({ type: 'parcel', id: state.id, state, recipient: state.sender })));
        }
        return record;
    }));
}

function freeTransportPublication(transport, scope) {
    const record = baseRecord('free-transport', transport, scope);
    record.statusKey = `status.freeTransport.${transport.status === 'OPEN' && !transport.active ? 'EXPIRED' : transport.status}`;
    record.publication = true;
    record.hasOrder = false;
    record.price = transport.priceUnit === 'NEGOTIABLE' ? null : transport.price;
    record.priceKey = transport.priceUnit === 'NEGOTIABLE' ? 'freeTransport.priceUnits.NEGOTIABLE' : `freeTransport.priceSuffix.${transport.priceUnit}`;
    record.vehicle = transport.vehicle;
    record.period = transport;
    return record;
}

async function loadFreeTransport(account, role, scope) {
    const [requests, owned] = await Promise.all([
        items(services.myFreeTransportRequests, { scope }),
        role === 'driver' ? items(services.myFreeTransports) : Promise.resolve([])
    ]);
    const transports = new Map(owned.map(transport => [transport.id, transport]));
    const missing = requests.filter(request => !transports.has(request.freeTransportId));
    for (const [id, transport] of await parents(missing, 'freeTransportId', services.getFreeTransport)) transports.set(id, transport);
    const publications = owned.filter(transport => belongsToScope(transport.active || transport.status === 'BOOKED', scope))
        .map(transport => freeTransportPublication(transport, scope));
    const orders = [];
    const pendingGroups = new Map();
    for (const request of requests) {
        const transport = transports.get(request.freeTransportId);
        const isDriver = transport.driver.id === account.id;
        if ((role === 'driver') !== isDriver) continue;
        if (role !== 'driver' && request.client.id !== account.id) continue;
        if (isDriver && scope !== 'history' && request.status === 'PENDING') {
            if (pendingGroups.has(transport.id)) {
                pendingGroups.get(transport.id).requestCount += 1;
                continue;
            }
        }
        const record = baseRecord('free-transport', transport, scope);
        record.id = `free-request:${request.id}`;
        record.createdAt = request.createdAt;
        record.date = request.date;
        record.description = request.description;
        record.statusKey = `status.freeTransportRequest.${request.status}`;
        record.group = scope === 'history' ? 'history' : request.status === 'ACCEPTED' ? 'agreed' : isDriver ? 'attention' : 'waiting';
        record.price = transport.priceUnit === 'NEGOTIABLE' ? null : transport.price;
        record.priceKey = transport.priceUnit === 'NEGOTIABLE' ? 'freeTransport.priceUnits.NEGOTIABLE' : `freeTransport.priceSuffix.${transport.priceUnit}`;
        record.person = isDriver ? request.client : transport.driver;
        record.vehicle = isDriver ? null : transport.vehicle;
        if (scope === 'history') {
            record.reviews.push({ type: 'freeTransportRequest', id: request.id, state: request, recipient: record.person });
        }
        if (isDriver && request.status === 'PENDING' && scope !== 'history') {
            record.actionKey = 'orders.reviewRequests';
            record.requestCount = 1;
            record.description = null;
            record.person = null;
            pendingGroups.set(transport.id, record);
        }
        orders.push(record);
    }
    return { orders, publications };
}

export async function loadOrders(account, role, scope = 'active') {
    if (!account) return { orders: [], publications: [] };
    const driver = role === 'driver' && Boolean(account.vehicle);
    const [owned, requests, free] = await Promise.all([
        driver ? loadDriverTrips(scope) : loadClientPublications(scope),
        driver ? loadDriverOffers(scope) : loadClientTripRequests(scope),
        loadFreeTransport(account, driver ? 'driver' : 'client', scope)
    ]);
    return {
        orders: sortRecords([...owned.filter(record => record.hasOrder), ...requests, ...free.orders]),
        publications: sortRecords([...owned, ...free.publications])
    };
}

function routeHeading(record) {
    if (record.route.mode === 'AREA') {
        return h('h3', { class: 'order-card__route', text: record.route.area?.label || '' });
    }
    const label = place => place?.localityName || place?.label || '';
    return h('h3', { class: 'order-card__route' },
        h('span', { text: label(record.route.from) }), appIcon('arrow-right', 19),
        h('span', { text: label(record.route.to) }));
}

function personRow(record) {
    if (!record.person && !record.vehicle) return null;
    const vehicleName = record.vehicle ? `${record.vehicle.brand} ${record.vehicle.model}` : '';
    return h('div', { class: 'order-card__person' },
        record.person ? avatar(record.person.name) : null,
        h('div', { class: 'order-card__person-text' },
            record.person ? h('span', { text: record.person.name }) : null,
            vehicleName ? h('span', { class: 'sg-muted', text: vehicleName }) : null),
        record.vehicle ? h('span', { class: 'order-card__vehicle', 'aria-hidden': 'true' },
            appIcon(['PORTER', 'GAZELLE', 'TRUCK'].includes(record.vehicle.type) ? 'truck' : 'car', 34)) : null);
}

export function renderOrderCard(record) {
    const attention = record.group === 'attention';
    const history = record.group === 'history';
    const statusKey = history || record.publication && !record.hasOrder ? record.statusKey : `orders.groups.${record.group}`;
    const hasPrice = record.price !== null && record.price !== undefined && record.price !== '';
    const reviewEntries = record.reviews.filter(entry => supportsReview(entry.type) && (entry.state.canReview || entry.state.myReview));
    return h('article', { class: `sg-card order-card order-card--${record.group}`, dataset: { orderId: record.id } },
        h('div', { class: 'order-card__top' },
            h('span', { class: `order-card__status order-card__status--${record.group}` },
                h('span', { class: 'order-card__dot', 'aria-hidden': 'true' }), h('span', { i18n: statusKey })),
            h('span', { class: 'order-card__type sg-muted', i18n: `orders.types.${record.type}` })),
        h('div', { class: 'order-card__heading' }, routeHeading(record),
            hasPrice ? h('div', { class: 'order-card__price' }, moneyEl(record.price, 'strong'),
                h('small', { class: 'sg-muted', i18n: record.priceKey })) : null),
        record.description || record.weightKg != null ? h('p', { class: 'order-card__description sg-muted' },
            record.description ? h('span', { text: record.description }) : null,
            record.weightKg != null ? h('span', { i18n: 'card.weight', i18nParams: { weight: formatNumber(record.weightKg, 3) } }) : null) : null,
        record.date || record.departureAt ? h('p', { class: 'order-card__date sg-muted' },
            record.date ? dateTimeEl(`${record.date}T12:00:00+06:00`, 'date') : dateTimeEl(record.departureAt)) : null,
        record.period ? h('p', { class: 'order-card__date sg-muted' }, dateTimeEl(record.period.availableFrom), ' · ', dateTimeEl(record.period.availableUntil)) : null,
        !hasPrice && record.priceKey === 'freeTransport.priceUnits.NEGOTIABLE' ? h('p', { class: 'sg-muted', i18n: record.priceKey }) : null,
        record.offerCount ? h('p', { class: 'order-card__count', i18n: 'orders.offers', i18nParams: { count: record.offerCount } }) : null,
        record.requestCount ? h('p', { class: 'order-card__count', i18n: 'orders.requests', i18nParams: { count: record.requestCount } }) : null,
        record.confirmedCount ? h('p', { class: 'sg-muted', i18n: 'orders.confirmed', i18nParams: { count: record.confirmedCount } }) : null,
        personRow(record),
        h('a', { class: `sg-btn ${attention ? 'sg-btn--primary order-card__primary' : 'sg-btn--ghost order-card__open'}`, href: record.href },
            h('span', { i18n: record.actionKey }), h('span', { class: attention ? 'order-card__arrow' : '' }, appIcon('chevron-right', 20))),
        reviewEntries.length ? h('div', { class: 'order-card__reviews' }, reviewEntries.map(entry =>
            h('div', {}, reviewEntries.length > 1 ? h('p', { class: 'sg-muted', text: entry.recipient.name }) : null,
                reviewWidget(entry.type, entry.id, entry.state, entry.recipient)))) : null);
}

export async function renderOrders(container, options = {}) {
    const { account, role = 'client', scope = 'active', limit = null, publicationsOnly = false } = options;
    const token = (renders.get(container) || 0) + 1;
    renders.set(container, token);
    if (!account) {
        const next = encodeURIComponent('/?view=my');
        renderState(container, 'empty', { titleKey: 'my.guestTitle', textKey: 'my.guestText', icon: 'user',
            action: h('a', { class: 'sg-btn sg-btn--primary', href: `/login.html?next=${next}`, i18n: 'nav.login' }) });
        return { total: 0, publications: 0 };
    }
    renderState(container, 'loading');
    try {
        const data = await loadOrders(account, role, scope);
        if (renders.get(container) !== token) return null;
        const records = publicationsOnly ? data.publications : data.orders;
        const shown = limit === null ? records : records.slice(0, Math.max(0, limit));
        container.replaceChildren();
        container.removeAttribute('aria-busy');
        container.classList.add('orders-list');
        if (!shown.length) {
            renderState(container, 'empty', {
                icon: scope === 'history' ? 'history' : 'list',
                titleKey: scope === 'history' ? 'orders.emptyHistory' : publicationsOnly ? 'orders.emptyPublications' : 'orders.emptyActive',
                textKey: scope === 'history' ? 'my.empty.historyText' : publicationsOnly ? 'orders.publishHint' : 'orders.emptyHint',
                action: scope === 'history' ? null : h('a', { class: 'sg-btn sg-btn--outline',
                    href: publicationsOnly ? '/create.html' : '/?view=search', i18n: publicationsOnly ? 'nav.create' : 'nav.search' })
            });
        } else {
            container.append(...shown.map(renderOrderCard));
            mountReviews(container);
            translate(container);
        }
        return { total: data.orders.length, publications: data.publications.length };
    } catch (error) {
        if (renders.get(container) !== token) return null;
        renderState(container, 'error', { titleKey: 'orders.loadError', textKey: 'states.errorText',
            onRetry: () => renderOrders(container, options) });
        return { total: null, publications: null, error };
    }
}
