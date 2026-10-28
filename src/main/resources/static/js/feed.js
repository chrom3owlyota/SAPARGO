import { ratingBadge, loadRatings } from './reviews.js';
import { initPage, setActiveNavigation } from './layout.js';
import { getRole, setRole } from './role-mode.js';
import { appIcon } from './icons.js';
import { renderOrders } from './orders-dashboard.js';
import { createFavoriteButton } from './favorite-button.js';
import { services } from './services.js';
import { setText, translate, t } from './i18n.js';
import {
    h, icon, avatar, dateTimeEl, moneyEl, statusBadge, routeTitle, renderState, clearFieldErrors,
    showFieldError, formatNumber, todayKey, addDaysKey, errorKey
} from './ui.js';
import { bindPlaceInput, getPlace, setPlace } from './place-input.js';
import { freeTransportCard, syncFreeTransportSearch, collectFreeTransportSearch, freeTransportQuery } from './free-transport.js';

const PAGE_SIZE = 9;

const MODES = ['freeTransport', 'passenger', 'parcel', 'cargo', 'parcelOrders', 'rides'];
const SEARCH_KEYS = ['mode', 'fromKey', 'fromLabel', 'fromName', 'toKey', 'toLabel', 'toName', 'date', 'vehicleType', 'minSeats', 'maxPrice', 'freeMode', 'areaKey', 'areaLabel', 'areaName'];

const elements = {
    form: document.getElementById('search-form'),
    homeSections: document.getElementById('home-sections'),
    searchPage: document.getElementById('search-page'),
    homeOrders: document.getElementById('home-orders'),
    homeDiscover: document.getElementById('home-discover'),
    homeDirections: document.getElementById('home-directions'),
    from: document.getElementById('search-from'),
    to: document.getElementById('search-to'),
    date: document.getElementById('search-date'),
    today: document.getElementById('search-today'),
    tomorrow: document.getElementById('search-tomorrow'),
    minSeats: document.getElementById('search-min-seats'),
    minSeatsField: document.getElementById('search-min-seats-field'),
    maxPrice: document.getElementById('search-max-price'),
    maxPriceField: document.getElementById('search-max-price-field'),
    vehicle: document.getElementById('search-vehicle'),
    vehicleField: document.getElementById('search-vehicle-field'),
    submit: document.getElementById('search-submit'),
    reset: document.getElementById('search-reset'),
    swap: document.getElementById('search-swap'),
    results: document.getElementById('results'),
    title: document.getElementById('results-title'),
    subtitle: document.getElementById('results-subtitle'),
    loadMore: document.getElementById('load-more'),
    panelFeed: document.getElementById('panel-feed'),
    panelMy: document.getElementById('panel-my'),
    myList: document.getElementById('my-list')
};

const search = { mode: 'passenger', filters: null, page: 0, loaded: 0, total: 0, token: 0, showResults: false };
let account = null;
let myTab = 'requests';
let currentView = 'home';
let homeToken = 0;
let myScope = window.location.hash === '#my-history' ? 'history' : 'active';
let myToken = 0;
let initialized = false;

function readUrlState() {
    const params = new URLSearchParams(window.location.search);
    const mode = params.get('mode');
    search.mode = MODES.includes(mode) ? mode : 'passenger';
    search.filters = null;
    search.showResults = params.get('view') === 'search' || params.has('mode') || window.location.hash === '#search';

    if (search.mode === 'freeTransport') {
        const freeMode = ['ROUTE', 'AREA'].includes(params.get('freeMode')) ? params.get('freeMode') : '';
        const location = name => params.get(`${name}Key`) ? {
            label: params.get(`${name}Label`) || params.get(`${name}Name`) || '',
            localityKey: params.get(`${name}Key`), localityName: params.get(`${name}Name`) || params.get(`${name}Label`) || ''
        } : null;
        const vehicleType = ['CAR', 'MINIVAN', 'PORTER', 'GAZELLE', 'TRUCK'].includes(params.get('vehicleType')) ? params.get('vehicleType') : '';
        const filters = { freeMode, from: freeMode === 'AREA' ? null : location('from'), to: freeMode === 'AREA' ? null : location('to'),
            area: freeMode === 'AREA' ? location('area') : null, date: params.get('date') || '', vehicleType };
        if (Object.values(filters).some(Boolean)) search.filters = filters;
        return;
    }

    if (search.mode === 'parcelOrders') {
        const fromKey = params.get('fromKey');
        const toKey = params.get('toKey');
        const date = params.get('date');
        if (fromKey || toKey || date) {
            search.filters = {
                from: fromKey ? { label: params.get('fromLabel') || '', localityKey: fromKey, localityName: params.get('fromName') || params.get('fromLabel') || '' } : null,
                to: toKey ? { label: params.get('toLabel') || '', localityKey: toKey, localityName: params.get('toName') || params.get('toLabel') || '' } : null,
                date: date || '',
                vehicleType: ''
            };
        }
        return;
    }

    const location = name => params.get(`${name}Key`) ? {
        label: params.get(`${name}Label`) || params.get(`${name}Name`) || '',
        localityKey: params.get(`${name}Key`),
        localityName: params.get(`${name}Name`) || params.get(`${name}Label`) || ''
    } : null;
    const filters = {
        from: location('from'), to: location('to'), date: params.get('date') || '',
        minSeats: search.mode === 'passenger' ? params.get('minSeats') || '' : '',
        maxPrice: search.mode === 'passenger' ? params.get('maxPrice') || '' : '',
        vehicleType: params.get('vehicleType') || ''
    };
    if (Object.values(filters).some(Boolean)) search.filters = filters;
}

function writeUrlState() {
    const params = new URLSearchParams(window.location.search);
    SEARCH_KEYS
        .forEach(key => params.delete(key));
    params.set('mode', search.mode);
    params.set('view', 'search');
    params.delete('section');
    params.delete('scope');
    if (search.filters) {
        const { from, to, date, vehicleType, minSeats, maxPrice } = search.filters;
        if (from?.localityKey) {
            params.set('fromKey', from.localityKey);
            params.set('fromLabel', from.label || '');
            params.set('fromName', from.localityName || from.label || '');
        }
        if (to?.localityKey) {
            params.set('toKey', to.localityKey);
            params.set('toLabel', to.label || '');
            params.set('toName', to.localityName || to.label || '');
        }
        if (date) params.set('date', date);
        if (vehicleType) params.set('vehicleType', vehicleType);
        if (search.mode === 'freeTransport') {
            const { freeMode, area } = search.filters;
            if (freeMode) params.set('freeMode', freeMode);
            if (area?.localityKey) {
                params.set('areaKey', area.localityKey);
                params.set('areaLabel', area.label || '');
                params.set('areaName', area.localityName || area.label || '');
            }
        }
        if (search.mode === 'passenger') {
            if (minSeats !== undefined && minSeats !== null && minSeats !== '') params.set('minSeats', minSeats);
            if (maxPrice !== undefined && maxPrice !== null && maxPrice !== '') params.set('maxPrice', maxPrice);
        }
    }
    const query = params.toString();
    const target = `${window.location.pathname}${query ? '?' + query : ''}`;
    const current = `${window.location.pathname}${window.location.search}${window.location.hash}`;
    if (target !== current) history.pushState({ search: true }, '', target);
}

function refreshVehicleOptions() {
    const cargoMode = search.mode === 'cargo';
    const previous = elements.vehicle.value || search.filters?.vehicleType || '';
    const types = cargoMode
        ? ['PORTER', 'GAZELLE', 'TRUCK']
        : ['CAR', 'MINIVAN', 'PORTER', 'GAZELLE', 'TRUCK'];
    const options = [{ value: '', key: cargoMode ? 'search.anyVehicle' : 'search.anyTripVehicle' },
        ...types.map(type => ({ value: type, key: `vehicleType.${type}` }))];
    elements.vehicle.replaceChildren(...options.map(({ value, key }) => {
        const option = document.createElement('option');
        option.value = value;
        option.dataset.i18n = key;
        option.textContent = t(key);
        return option;
    }));
    elements.vehicle.value = types.includes(previous) ? previous : '';
    if (search.filters) search.filters.vehicleType = elements.vehicle.value;
}

function applyMode() {
    document.querySelectorAll('[data-mode]').forEach(button => {
        const active = button.dataset.mode === search.mode;
        button.hidden = !availableModes().includes(button.dataset.mode);
        button.classList.toggle('is-active', active);
        button.setAttribute('aria-checked', String(active));
        button.tabIndex = active ? 0 : -1;
    });
    elements.minSeatsField.hidden = search.mode !== 'passenger';
    elements.maxPriceField.hidden = search.mode !== 'passenger';
    elements.vehicleField.hidden = ['parcelOrders', 'rides'].includes(search.mode);
    elements.form.classList.toggle('feed-search--cargo', search.mode === 'cargo');
    refreshVehicleOptions();
    syncFreeTransportSearch(elements.form, search.mode === 'freeTransport');
}

function updateDateShortcutState() {
    const chosen = elements.date.value;
    [[elements.today, 0], [elements.tomorrow, 1]].forEach(([button, offset]) => {
        const active = chosen === addDaysKey(todayKey(), offset);
        button.classList.toggle('is-active', active);
        button.setAttribute('aria-pressed', String(active));
    });
}

function fillFormFromFilters() {
    elements.date.min = todayKey();
    elements.form.reset();
    elements.from.place = null;
    elements.to.place = null;
    elements.form.elements.area.place = null;
    elements.form.elements.freeMode.value = search.filters?.freeMode || '';
    if (search.filters?.area) setPlace(elements.form.elements.area, search.filters.area);
    syncFreeTransportSearch(elements.form, search.mode === 'freeTransport');
    if (!search.filters) {
        updateDateShortcutState();
        return;
    }
    const { from, to, date, vehicleType, minSeats, maxPrice } = search.filters;
    if (from?.label) setPlace(elements.from, from);
    if (to?.label) setPlace(elements.to, to);
    elements.date.value = date || '';
    elements.minSeats.value = minSeats || '';
    elements.maxPrice.value = maxPrice || '';
    elements.vehicle.value = vehicleType || '';
    updateDateShortcutState();
}

function resultsHeading() {
    elements.reset.hidden = !search.filters;
    if (search.filters) {
        const { from, to, date, area } = search.filters;
        if (area) {
            elements.title.removeAttribute('data-i18n');
            elements.title.textContent = area.localityName || area.label;
        } else if (from && to) {
            elements.title.removeAttribute('data-i18n');
            elements.title.textContent = `${from.localityName || from.label} → ${to.localityName || to.label}`;
        } else {
            setText(elements.title, `feed.titles.${search.mode}`);
        }
        if (date) {
            elements.subtitle.replaceChildren(dateTimeEl(`${date}T12:00:00+06:00`, 'date', 'span'));
        } else {
            setText(elements.subtitle, `feed.subtitles.${search.mode}`);
        }
        return;
    }
    setText(elements.title, `feed.titles.${search.mode}`);
    setText(elements.subtitle, `feed.subtitles.${search.mode}`);
}

function tripCard(trip) {
    const parcelsOnly = trip.offeredSeats === 0;
    const vehicle = trip.vehicle;
    return h('article', { class: 'sg-card feed-card' },
        h('div', { class: 'feed-card__top' },
            h('span', { class: 'sg-chip', i18n: 'card.trip' }),
            trip.allowsParcels ? h('span', { class: 'feed-card__flag' }, icon('bag', 0.8), h('span', { i18n: 'card.parcelsAllowed' })) : null),
        routeTitle(trip.from, trip.to),
        h('ul', { class: 'sg-meta' },
            h('li', {}, icon('calendar', 0.85), dateTimeEl(trip.departureAt)),
            h('li', {}, icon('nut', 0.85), h('span', { text: `${vehicle.brand} ${vehicle.model}, ${vehicle.color}` })),
            parcelsOnly
                ? h('li', {}, icon('bag', 0.85), h('span', { i18n: 'card.parcelsOnly' }))
                : h('li', {}, icon('users', 0.85), h('span', { i18n: 'card.seatsFree', i18nParams: { count: trip.availableSeats } })),
            trip.allowsBaggage ? h('li', {}, icon('check', 0.85), h('span', { i18n: 'card.baggageAllowed' })) : null),
        h('div', { class: 'feed-card__person' }, avatar(trip.driver.name), h('span', { text: trip.driver.name }), ratingBadge(trip.driver)),
        h('div', { class: 'feed-card__footer' },
            parcelsOnly
                ? h('span', { class: 'feed-card__price feed-card__price--muted', i18n: 'card.priceByAgreement' })
                : h('span', { class: 'feed-card__price' }, moneyEl(trip.pricePerPassenger), h('span', { i18n: 'card.perPassenger' })),
            h('a', { class: 'sg-btn sg-btn--outline sg-btn--sm', href: `/details.html?type=trip&id=${trip.id}`, i18n: 'card.details' })));
}

function cargoCard(cargo) {
    return h('article', { class: 'sg-card feed-card' },
        h('div', { class: 'feed-card__top' },
            h('span', { class: 'sg-chip sg-chip--dark', i18n: 'card.cargo' }),
            h('span', { class: 'feed-card__flag' }, icon('nut', 0.8), h('span', { i18n: `vehicleType.${cargo.vehicleType}` }))),
        h('h3', { class: 'feed-card__cargo-type', text: cargo.cargoType }),
        routeTitle(cargo.from, cargo.to, 'p', 'sg-route sg-route--sm'),
        h('ul', { class: 'sg-meta' },
            h('li', {}, icon('calendar', 0.85), dateTimeEl(cargo.departureAt)),
            h('li', {}, icon('location', 0.85), h('span', { text: `${cargo.from.label} → ${cargo.to.label}` })),
            h('li', {}, icon('database', 0.85), h('span', { i18n: 'card.weight', i18nParams: { weight: formatNumber(cargo.weightKg, 3) } }))),
        h('div', { class: 'feed-card__person' }, avatar(cargo.client.name), h('span', { text: cargo.client.name })),
        h('div', { class: 'feed-card__footer' },
            h('span', { class: 'feed-card__budget' }, h('span', { class: 'sg-muted', i18n: 'card.budget' }), moneyEl(cargo.budget, 'strong')),
            h('a', { class: 'sg-btn sg-btn--outline sg-btn--sm', href: `/details.html?type=cargo&id=${cargo.id}`, i18n: 'card.details' })));
}


function directionSearchHref(direction, target = {}) {
    const fromName = direction.from.localityName || direction.from.localityKey;
    const toName = direction.to.localityName || direction.to.localityKey;
    const params = new URLSearchParams({
        view: 'search',
        mode: target.mode || defaultMode(),
        fromKey: direction.from.localityKey,
        fromLabel: fromName,
        fromName,
        toKey: direction.to.localityKey,
        toLabel: toName,
        toName,
        date: target.date || todayKey()
    });
    return `/?${params.toString()}`;
}

function dateKeyInBishkek(value) {
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return null;
    const parts = new Intl.DateTimeFormat('en', {
        timeZone: 'Asia/Bishkek', year: 'numeric', month: '2-digit', day: '2-digit'
    }).formatToParts(date);
    const values = Object.fromEntries(parts.map(part => [part.type, part.value]));
    return `${values.year}-${values.month}-${values.day}`;
}

async function nearestPublicationTarget(direction) {
    const route = {
        page: 0,
        size: 1,
        fromLocalityKey: direction.from.localityKey,
        toLocalityKey: direction.to.localityKey
    };
    const candidates = getRole(account) === 'driver' ? [
        { mode: 'rides', load: () => services.searchRideRequests(route) },
        { mode: 'parcelOrders', load: () => services.searchParcelOrders(route) },
        { mode: 'cargo', load: () => services.searchCargo(route) }
    ] : [
        { mode: 'passenger', load: () => services.searchTrips({ ...route, mode: 'passenger' }) },
        { mode: 'parcel', load: () => services.searchTrips({ ...route, mode: 'parcel' }) }
    ];
    for (const candidate of candidates) {
        try {
            const result = await candidate.load();
            const item = result.items?.[0];
            if (!item) continue;
            const date = item.date || dateKeyInBishkek(item.departureAt);
            if (date) return { mode: candidate.mode, date };
        } catch {
            // A failure in one search mode must not block the other modes.
        }
    }
    return { mode: defaultMode(), date: todayKey() };
}

function openPopularDirection(event, direction) {
    if (event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
    event.preventDefault();
    const card = event.currentTarget;
    if (card.dataset.loading === 'true') return;
    card.dataset.loading = 'true';
    card.setAttribute('aria-busy', 'true');
    void nearestPublicationTarget(direction).then(target => {
        window.location.assign(directionSearchHref(direction, target));
    });
}

function popularDirectionCard(direction) {
    const fromName = direction.from.localityName || direction.from.localityKey;
    const toName = direction.to.localityName || direction.to.localityKey;
    return h('a', {
            class: 'feed-direction-card',
            href: directionSearchHref(direction),
            'aria-label': `${fromName} → ${toName}`,
            on: { click: event => openPopularDirection(event, direction) }
        },
        h('span', { class: 'feed-direction-card__route' },
            h('span', { text: fromName }),
            icon('arrow-right', 0.85),
            h('span', { text: toName })),
        h('span', {
            class: 'feed-direction-card__count',
            i18n: 'home.publicationCount',
            i18nParams: { count: direction.publicationCount }
        }));
}

function showHomeCards(container, items, renderCard) {
    container.removeAttribute('aria-busy');
    if (!items.length) {
        renderState(container, 'empty', { icon: 'search', titleKey: 'home.noOffers' });
        return;
    }
    container.replaceChildren(...items.map(item => publicCard(item, renderCard)));
    translate(container);
    loadRatings(container);
}

function publicCard(item, renderer) {
    const card = renderer(item);
    const author = item.driver || item.client || item.sender || item.passenger;
    if (account && author?.id !== account.id) {
        const type = renderer === freeTransportCard ? 'free-transport'
            : renderer === cargoCard ? 'cargo' : renderer === rideCard ? 'ride'
            : renderer === parcelOrderCard ? 'parcel' : 'trip';
        const favorite = createFavoriteButton({ account, publication: { type, id: item.id } });
        if (favorite) (card.querySelector('.feed-card__footer') || card).append(favorite);
    }
    return card;
}

function availableModes() {
    return getRole(account) === 'driver'
        ? ['rides', 'parcelOrders', 'cargo']
        : ['passenger', 'parcel', 'freeTransport'];
}

function defaultMode() {
    if (getRole(account) !== 'driver') return 'passenger';
    return ['PORTER', 'GAZELLE', 'TRUCK'].includes(account?.vehicle?.type) ? 'cargo' : 'rides';
}

function renderHomeHeading() {
    const role = getRole(account);
    const name = account?.name?.trim().split(/\s+/)[0];
    setText(document.getElementById('home-greeting'), name ? 'dashboard.greeting' : 'dashboard.welcome', { name });
    setText(document.getElementById('home-lead'), `dashboard.lead.${role}`);
    const context = document.getElementById('home-context');
    context.textContent = role === 'driver' && account?.vehicle
        ? `${account.vehicle.brand} ${account.vehicle.model}` : t('dashboard.country');
    for (const id of ['search-context', 'my-context']) {
        setText(document.getElementById(id), `dashboard.context.${role}`);
    }
    setText(document.getElementById('home-services-title'), role === 'driver' ? 'dashboard.driverServicesTitle' : 'dashboard.servicesTitle');
    const mode = defaultMode();
    setText(document.getElementById('home-discover-title'), role === 'driver' ? 'dashboard.driverDiscoverTitle' : 'dashboard.discoverTitle');
    document.getElementById('home-discover-all').href = `/?view=search&mode=${mode}`;
    const choices = role === 'driver' ? [
        ['car', 'rides', '/?view=search&mode=rides'],
        ['package', 'parcels', '/?view=search&mode=parcelOrders'],
        ['truck', 'cargo', '/?view=search&mode=cargo'],
        ['paw', 'animals', '/animals.html?view=search']
    ] : [
        ['car', 'trip', '/?view=search&mode=passenger'],
        ['package', 'parcel', '/?view=search&mode=parcel'],
        ['truck', 'cargo', '/?view=search&mode=freeTransport'],
        ['paw', 'animals', '/animals.html']
    ];
    document.getElementById('home-services').replaceChildren(...choices.map(([symbol, key, href]) =>
        h('a', { class: 'dashboard-service', href },
            h('span', { class: 'dashboard-service__icon' }, appIcon(symbol, 26)),
            h('span', { i18n: `dashboard.services.${key}` }))));
    const driverActions = document.getElementById('home-driver-actions');
    driverActions.hidden = role !== 'driver';
    if (role === 'driver') {
        driverActions.replaceChildren(
            h('a', { class: 'dashboard-driver-action', href: '/create.html?type=free-transport' },
                appIcon('truck', 28), h('span', {},
                    h('strong', { i18n: 'freeTransport.publish' }),
                    h('span', { class: 'sg-muted', i18n: 'dashboard.freeTransportLead' })), appIcon('chevron-right')),
            h('a', { class: 'sg-btn sg-btn--primary', href: '/create.html?type=trip' },
                h('span', { i18n: 'dashboard.createTrip' }), appIcon('plus', 20)));
    }
    const otherRole = document.getElementById('my-other-role');
    otherRole.hidden = !account?.vehicle;
    setText(otherRole, role === 'driver' ? 'dashboard.clientOrders' : 'dashboard.driverOrders');
}

async function loadHomeDiscover() {
    const token = ++homeToken;
    const mode = defaultMode();
    renderState(elements.homeDiscover, 'loading');
    try {
        const result = await FETCHERS[mode]({ page: 0, size: 2, ...(mode === 'passenger' ? { mode } : {}) });
        if (token !== homeToken) return;
        showHomeCards(elements.homeDiscover, result.items || [], RENDERERS[mode]);
    } catch (error) {
        if (token !== homeToken) return;
        renderState(elements.homeDiscover, 'error', { textKey: errorKey(error), onRetry: loadHomeDiscover });
    }
}

async function loadHomeDirections() {
    renderState(elements.homeDirections, 'loading');
    try {
        const result = await services.popularDirections();
        const items = result.items || [];
        elements.homeDirections.removeAttribute('aria-busy');
        if (!items.length) {
            renderState(elements.homeDirections, 'empty', { icon: 'map', titleKey: 'home.noOffers' });
            return;
        }
        elements.homeDirections.replaceChildren(...items.map(popularDirectionCard));
        translate(elements.homeDirections);
    } catch (error) {
        renderState(elements.homeDirections, 'error', { textKey: errorKey(error), onRetry: loadHomeDirections });
    }
}

function loadHomeSections() {
    renderHomeHeading();
    const role = getRole(account);
    const all = document.getElementById('home-orders-all');
    setText(all, 'dashboard.allOrders');
    void renderOrders(elements.homeOrders, { account, role, limit: 3 }).then(counts => {
        if (getRole(account) !== role || !counts) return;
        setText(all, counts.total ? 'dashboard.allCount' : 'dashboard.allOrders', { count: counts.total });
        all.append(appIcon('chevron-right', 16));
    });
    void loadHomeDiscover();
    void loadHomeDirections();
}

function parcelOrderCard(order) {
    return h('article', { class: 'sg-card feed-card' },
        h('div', { class: 'feed-card__top' },
            h('span', { class: 'sg-chip', i18n: 'card.parcelOrder' }),
            statusBadge('parcelOrder', order.status)),
        routeTitle(order.from, order.to),
        h('ul', { class: 'sg-meta' },
            h('li', {}, icon('calendar', 0.85), dateTimeEl(`${order.date}T12:00:00+06:00`, 'date')),
            h('li', {}, icon('bag', 0.85), h('span', { i18n: `parcelCategory.${order.category}` })),
            h('li', {}, icon('database', 0.85), h('span', { i18n: 'card.weight', i18nParams: { weight: formatNumber(order.weightKg, 3) } }))),
        h('div', { class: 'feed-card__person' }, avatar(order.sender.name), h('span', { text: order.sender.name })),
        h('div', { class: 'feed-card__footer' },
            h('span', { class: 'feed-card__budget' }, h('span', { class: 'sg-muted', i18n: 'card.budget' }), moneyEl(order.budget, 'strong')),
            h('a', { class: 'sg-btn sg-btn--outline sg-btn--sm', href: `/details.html?type=parcel&id=${order.id}`, i18n: 'card.details' })));
}


function rideCard(ride) {
    return h('article', { class: 'sg-card feed-card' },
        h('div', { class: 'feed-card__top' },
            h('span', { class: 'sg-chip sg-chip--dark', i18n: 'card.ride' }),
            h('span', { class: 'feed-card__flag' }, icon('receiver', 0.8), h('span', { i18n: `contactMethod.${ride.contactMethod}` }))),
        routeTitle(ride.from, ride.to),
        h('ul', { class: 'sg-meta' },
            h('li', {}, icon('calendar', 0.85), dateTimeEl(ride.departureAt)),
            h('li', {}, icon('users', 0.85), h('span', { i18n: 'card.passengers', i18nParams: { count: ride.passengers } })),
            h('li', {}, icon('bag', 0.85), h('span', { i18n: ride.baggage ? 'card.withBaggage' : 'card.noBaggage' }))),
        h('div', { class: 'feed-card__person' }, avatar(ride.passenger.name), h('span', { text: ride.passenger.name })),
        h('div', { class: 'feed-card__footer' },
            ride.desiredPrice != null
                ? h('span', { class: 'feed-card__price' }, moneyEl(ride.desiredPrice), h('span', { i18n: 'card.perPassenger' }))
                : h('span', { class: 'feed-card__price feed-card__price--muted', i18n: 'card.priceNotSet' }),
            h('a', { class: 'sg-btn sg-btn--outline sg-btn--sm', href: `/details.html?type=ride&id=${ride.id}`, i18n: 'card.details' })));
}

const FETCHERS = {
    freeTransport: params => services.searchFreeTransports(params),
    passenger: params => services.searchTrips(params),
    parcel: params => services.searchTrips(params),
    cargo: params => services.searchCargo(params),
    rides: params => services.searchRideRequests(params)
};
const RENDERERS = { freeTransport: freeTransportCard, passenger: tripCard, parcel: tripCard, cargo: cargoCard, rides: rideCard };

function buildQuery(page) {
    const params = { page, size: PAGE_SIZE };
    if (search.mode === 'freeTransport') return { ...params, ...freeTransportQuery(search.filters || {}) };
    if (search.mode === 'parcelOrders') {
        if (search.filters?.from?.localityKey) params.fromLocalityKey = search.filters.from.localityKey;
        if (search.filters?.to?.localityKey) params.toLocalityKey = search.filters.to.localityKey;
        if (search.filters?.date) params.date = search.filters.date;
        return params;
    }
    if (search.mode === 'passenger' || search.mode === 'parcel') params.mode = search.mode;


    if (search.filters) {
        if (search.filters.from) params.fromLocalityKey = search.filters.from.localityKey;
        if (search.filters.to) params.toLocalityKey = search.filters.to.localityKey;
        params.date = search.filters.date;
        if (search.filters.vehicleType && search.mode !== 'rides') params.vehicleType = search.filters.vehicleType;
        if (search.mode === 'passenger') {
            if (search.filters.minSeats !== undefined && search.filters.minSeats !== null && search.filters.minSeats !== '') {
                params.minSeats = search.filters.minSeats;
            }
            if (search.filters.maxPrice !== undefined && search.filters.maxPrice !== null && search.filters.maxPrice !== '') {
                params.maxPrice = search.filters.maxPrice;
            }
        }
    }
    return params;
}

function emptyAction() {
    if (!search.filters) {
        const type = getRole(account) === 'driver' ? 'trip'
            : ({ passenger: 'ride', parcel: 'parcel', freeTransport: 'cargo' }[search.mode] || 'cargo');

        return h('a', { class: 'sg-btn sg-btn--primary', href: `/create.html?type=${type}`, i18n: `feed.empty.publish.${type}` });
    }
    return h('button', { type: 'button', class: 'sg-btn sg-btn--outline', i18n: 'search.reset', on: { click: resetSearch } });
}

async function loadResults({ append = false } = {}) {
    if (append && elements.loadMore.disabled) return;
    elements.loadMore.disabled = true;
    const token = ++search.token;
    const page = append ? search.page + 1 : 0;
    if (!append) {
        elements.loadMore.hidden = true;
        renderState(elements.results, 'loading');
    }
    try {
        const fetcher = FETCHERS[search.mode]
            || (search.mode === 'parcelOrders'
                ? params => services.searchParcelOrders(params)
                : params => services.searchTrips(params));
        const data = await fetcher(buildQuery(page));

        if (token !== search.token) return;
        search.page = data.page;
        search.total = data.totalElements;
        if (!append) {
            elements.results.replaceChildren();
            elements.results.removeAttribute('aria-busy');
            search.loaded = 0;
        }
        if (!data.items.length && !append) {
            renderState(elements.results, 'empty', {
                titleKey: search.filters ? 'feed.empty.searchTitle' : 'feed.empty.feedTitle',
                textKey: search.filters ? 'feed.empty.searchText' : 'feed.empty.feedText',
                action: emptyAction()
            });
            return;
        }

        const render = RENDERERS[search.mode]
            || (search.mode === 'parcelOrders' ? parcelOrderCard : tripCard);

        elements.results.append(...data.items.map(item => publicCard(item, render)));
        loadRatings(elements.results);
        search.loaded += data.items.length;
        elements.loadMore.hidden = search.loaded >= search.total;
    } catch (error) {
        if (token !== search.token) return;
        if (append) {
            setText(elements.loadMore, 'states.retryLoadMore');
            return;
        }
        renderState(elements.results, 'error', { textKey: error?.code ? errorKey(error) : 'states.errorText', onRetry: () => loadResults() });
    } finally {
        if (token === search.token) elements.loadMore.disabled = false;
    }
}

function runSearch() {
    search.showResults = true;
    writeUrlState();
    resultsHeading();
    selectTab('feed');
    setText(elements.loadMore, 'feed.loadMore');
    loadResults();
}

function readForm() {
    clearFieldErrors(elements.form);
    if (search.mode === 'freeTransport') {
        const { filters, errors } = collectFreeTransportSearch(elements.form);
        errors.forEach(([name, code]) => showFieldError(elements.form, name, code));
        if (errors.length) elements.form.querySelector('[aria-invalid="true"]')?.focus();
        return errors.length ? null : filters;
    }
    let valid = true;
    const invalid = (name, code) => {
        showFieldError(elements.form, name, code);
        valid = false;
    };
    const from = getPlace(elements.from);
    const to = getPlace(elements.to);
    const date = elements.date.value;
    const minSeats = search.mode === 'passenger' ? elements.minSeats.value.trim() : '';
    const maxPrice = search.mode === 'passenger' ? elements.maxPrice.value.trim() : '';

    if (elements.from.value.trim() && !from) invalid('from', 'choose_place');

    if (elements.to.value.trim() && !to) invalid('to', 'choose_place');

    if (date && date < todayKey()) invalid('date', 'must_be_future');

    if (minSeats) {
        if (!/^[0-9]+$/.test(minSeats)) invalid('minSeats', 'invalid');
        else if (!Number.isSafeInteger(Number(minSeats)) || Number(minSeats) < 1) invalid('minSeats', 'out_of_range');
    }
    if (maxPrice) {
        if (!/^[0-9]+(?:\.[0-9]{1,2})?$/.test(maxPrice)) invalid('maxPrice', 'invalid_money');
    }

    if (!valid) {
        elements.form.querySelector('[aria-invalid="true"]')?.focus();
        return null;
    }
    return { from, to, date, minSeats, maxPrice, vehicleType: elements.vehicle.value };
}

function resetSearch() {
    search.filters = null;
    search.page = 0;
    search.loaded = 0;
    search.total = 0;
    clearFieldErrors(elements.form);
    fillFormFromFilters();
    applyMode();
    runSearch();
}

function bindSearch() {
    bindPlaceInput(elements.from);
    bindPlaceInput(elements.to);
    bindPlaceInput(elements.form.elements.area);
    elements.form.elements.freeMode.addEventListener('change', () => {
        clearFieldErrors(elements.form);
        syncFreeTransportSearch(elements.form, search.mode === 'freeTransport');
    });
    elements.form.addEventListener('submit', event => {
        event.preventDefault();
        const filters = readForm();
        if (!filters) return;
        const hasFilters = Boolean(
            filters.from || filters.to || filters.date ||
            (search.mode === 'freeTransport' && (filters.area || filters.freeMode || filters.vehicleType)) ||
            (!['rides', 'parcelOrders'].includes(search.mode) && filters.vehicleType) ||
            (search.mode === 'passenger' && (filters.minSeats || filters.maxPrice))
        );
        search.filters = hasFilters ? filters : null;
        selectTab('feed');
        runSearch();
    });
    [[elements.today, 0], [elements.tomorrow, 1]].forEach(([button, offset]) => {
        button.addEventListener('click', () => {
            elements.date.value = addDaysKey(todayKey(), offset);
            updateDateShortcutState();
        });
    });
    elements.date.addEventListener('change', updateDateShortcutState);
    elements.swap.addEventListener('click', () => {
        const fromValue = elements.from.value;
        const fromPlace = elements.from.place;
        elements.from.value = elements.to.value;
        elements.from.place = elements.to.place;
        elements.to.value = fromValue;
        elements.to.place = fromPlace;
    });
    elements.reset.addEventListener('click', resetSearch);
    elements.loadMore.addEventListener('click', () => loadResults({ append: true }));
    window.addEventListener('popstate', restoreSearchFromUrl);
    document.querySelectorAll('[data-mode]').forEach(button => {
        button.addEventListener('click', () => {
            if (search.mode === button.dataset.mode) return;
            const resetFilters = search.mode === 'freeTransport' || button.dataset.mode === 'freeTransport';
            search.mode = button.dataset.mode;
            if (resetFilters) {
                search.filters = null;
                fillFormFromFilters();
                clearFieldErrors(elements.form);
            }
            if (search.mode !== 'passenger') {
                elements.minSeats.value = '';
                elements.maxPrice.value = '';
                if (search.filters) {
                    search.filters.minSeats = '';
                    search.filters.maxPrice = '';
                }
            }
            applyMode();
            selectTab('feed');
            runSearch();
        });
        button.addEventListener('keydown', event => {
            if (!['ArrowRight', 'ArrowLeft', 'ArrowDown', 'ArrowUp'].includes(event.key)) return;
            event.preventDefault();
            const step = ['ArrowRight', 'ArrowDown'].includes(event.key) ? 1 : -1;
            const modes = availableModes();
            const next = modes[(modes.indexOf(search.mode) + step + modes.length) % modes.length];
            const target = document.querySelector(`[data-mode="${next}"]`);
            target.focus();
            target.click();
        });
    });
}

function restoreSearchFromUrl() {
    readUrlState();
    const params = new URLSearchParams(location.search);
    myTab = params.get('section') === 'publications' ? 'publications' : 'requests';
    myScope = params.get('scope') === 'history' || location.hash === '#my-history' ? 'history' : 'active';
    if (!params.has('mode') || !availableModes().includes(search.mode)) search.mode = defaultMode();
    applyMode();
    fillFormFromFilters();
    clearFieldErrors(elements.form);
    resultsHeading();
    applyMyScope();
    const myPage = params.get('view') === 'my' || ['#my', '#my-history'].includes(location.hash);
    showView(myPage ? 'my' : search.showResults ? 'search' : 'home');
    if (currentView === 'search') loadResults();
}

function showView(view) {
    if (view !== 'search') search.token++;
    currentView = view;
    document.documentElement.dataset.view = view;
    elements.homeSections.hidden = view !== 'home';
    elements.searchPage.hidden = view !== 'search';
    elements.panelMy.hidden = view !== 'my';
    setActiveNavigation(view);
    if (view === 'my') loadMy();
    if (view === 'home') loadHomeSections();
}

function selectTab(tab) {
    showView(tab === 'my' ? 'my' : 'search');
}

function writeMyUrl() {
    const params = new URLSearchParams({ view: 'my' });
    if (myTab === 'publications') params.set('section', 'publications');
    if (myScope === 'history') params.set('scope', 'history');
    history.pushState(null, '', `/?${params}`);
}

function applyMyScope() {
    document.querySelectorAll('[data-my-scope]').forEach(item => {
        const active = item.dataset.myScope === myScope;
        item.setAttribute('aria-selected', String(active));
        item.classList.toggle('is-active', active);
    });
    document.querySelectorAll('[data-my-tab]').forEach(item => {
        const active = item.dataset.myTab === myTab;
        item.setAttribute('aria-selected', String(active));
        item.classList.toggle('is-active', active);
    });
}

function bindTabs() {
    document.addEventListener('click', event => {
        if (event.defaultPrevented || event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
        const link = event.target.closest('a[href]');
        if (!link || link.hasAttribute('download') || link.target && link.target !== '_self') return;
        const url = new URL(link.href);
        if (url.origin !== location.origin || !['/', '/index.html'].includes(url.pathname)) return;
        if (!['', '#search', '#my', '#my-history'].includes(url.hash)) return;
        if (url.searchParams.has('view') && !['home', 'search', 'my'].includes(url.searchParams.get('view'))) return;
        if (url.searchParams.has('mode') && !availableModes().includes(url.searchParams.get('mode'))) return;
        event.preventDefault();
        if (url.href !== location.href) history.pushState(null, '', url.pathname + url.search + url.hash);
        link.closest('dialog')?.close();
        restoreSearchFromUrl();
        window.scrollTo({ top: 0, behavior: 'instant' });
        document.querySelector('main')?.focus({ preventScroll: true });
    });
    document.querySelectorAll('[data-my-tab]').forEach(button => button.addEventListener('click', () => {
        myTab = button.dataset.myTab;
        writeMyUrl();
        applyMyScope();
        loadMy();
    }));
    document.querySelectorAll('[data-my-scope]').forEach(button => button.addEventListener('click', () => {
        myScope = button.dataset.myScope;
        writeMyUrl();
        applyMyScope();
        loadMy();
    }));
    document.getElementById('my-other-role').addEventListener('click', () => {
        setRole(getRole(account) === 'client' ? 'driver' : 'client', account);
    });
    window.addEventListener('hashchange', restoreSearchFromUrl);
}

async function loadMy() {
    const token = ++myToken;
    const link = document.getElementById('my-publications-link');
    link.hidden = myTab === 'publications';
    document.getElementById('my-publications-icon').replaceChildren(appIcon('megaphone'));
    const counts = await renderOrders(elements.myList, {
        account, role: getRole(account), scope: myScope, publicationsOnly: myTab === 'publications'
    });
    if (token !== myToken || !counts) return;
    const counter = document.getElementById('my-publications-count');
    counter.hidden = counts.publications == null;
    if (!counter.hidden) setText(counter, 'dashboard.publicationCount', { count: counts.publications });
    link.href = `/?view=my&section=publications${myScope === 'history' ? '&scope=history' : ''}`;
    setText(document.getElementById('my-page-title'), myTab === 'publications' ? 'my.tabs.publications' : 'dashboard.ordersTitle');
}

document.addEventListener('sapargo:language', () => {
    refreshVehicleOptions();
    resultsHeading();
    renderHomeHeading();
    if (currentView === 'home') loadHomeSections();
});

document.addEventListener('sapargo:role', () => {
    if (!account || !initialized) return;
    search.mode = defaultMode();
    search.filters = null;
    applyMode();
    fillFormFromFilters();
    renderHomeHeading();
    if (currentView === 'search') runSearch();
    else if (currentView === 'my') loadMy();
    else loadHomeSections();
});

async function start() {
    account = await initPage({ active: 'home' });
    const mode = new URLSearchParams(location.search).get('mode');
    if (account?.vehicle && mode) setRole(['cargo', 'parcelOrders', 'rides'].includes(mode) ? 'driver' : 'client', account);
    renderHomeHeading();
    bindSearch();
    bindTabs();
    initialized = true;
    restoreSearchFromUrl();
}

start();
