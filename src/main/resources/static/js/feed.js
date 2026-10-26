import { ratingBadge, loadRatings, reviewWidget, mountReviews, participantReviews } from './reviews.js';
import { initPage, loginHref } from './layout.js';
import { loadAllPages, services } from './services.js';
import { setText, translate, t } from './i18n.js';
import {
    h, icon, avatar, dateTimeEl, moneyEl, statusBadge, routeTitle, renderState, clearFieldErrors,
    showFieldError, formatNumber, todayKey, addDaysKey, errorKey
} from './ui.js';
import { bindPlaceInput, getPlace, setPlace } from './place-input.js';
import { freeTransportCard, freeTransportMyRow, freeTransportRequestMyRow, syncFreeTransportSearch, collectFreeTransportSearch, freeTransportQuery } from './free-transport.js';

const PAGE_SIZE = 9;

const MODES = ['freeTransport', 'passenger', 'parcel', 'cargo', 'parcelOrders', 'rides'];
const SEARCH_KEYS = ['mode', 'fromKey', 'fromLabel', 'fromName', 'toKey', 'toLabel', 'toName', 'date', 'vehicleType', 'minSeats', 'maxPrice', 'freeMode', 'areaKey', 'areaLabel', 'areaName'];

const elements = {
    form: document.getElementById('search-form'),
    homeSections: document.getElementById('home-sections'),
    homeTrips: document.getElementById('home-trips'),
    homeCargo: document.getElementById('home-cargo'),
    homeFreeTransports: document.getElementById('home-free-transports'),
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
let myTab = 'publications';
let myScope = window.location.hash === '#my-history' ? 'history' : 'active';
let myToken = 0;

function readUrlState() {
    const params = new URLSearchParams(window.location.search);
    const mode = params.get('mode');
    search.mode = MODES.includes(mode) ? mode : 'passenger';
    search.filters = null;
    search.showResults = params.has('mode') || (params.has('fromKey') && params.has('toKey') && params.has('date'));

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

    if (params.get('fromKey') && params.get('toKey') && params.get('date')) {
        const vehicleType = params.get('vehicleType') || '';
        const validVehicleTypes = search.mode === 'cargo'
            ? ['PORTER', 'GAZELLE', 'TRUCK']
            : ['CAR', 'MINIVAN', 'PORTER', 'GAZELLE', 'TRUCK'];
        search.filters = {
            from: { label: params.get('fromLabel') || '', localityKey: params.get('fromKey'), localityName: params.get('fromName') || params.get('fromLabel') || '' },
            to: { label: params.get('toLabel') || '', localityKey: params.get('toKey'), localityName: params.get('toName') || params.get('toLabel') || '' },
            date: params.get('date'),
            minSeats: search.mode === 'passenger' && params.has('minSeats') ? params.get('minSeats') : '',
            maxPrice: search.mode === 'passenger' && params.has('maxPrice') ? params.get('maxPrice') : '',
            vehicleType: validVehicleTypes.includes(vehicleType) ? vehicleType : ''
        };
    }
}

function writeUrlState() {
    const params = new URLSearchParams(window.location.search);
    SEARCH_KEYS
        .forEach(key => params.delete(key));
    params.set('mode', search.mode);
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
    const target = `${window.location.pathname}${query ? '?' + query : ''}${window.location.hash}`;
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
        button.classList.toggle('is-active', active);
        button.setAttribute('aria-checked', String(active));
        button.tabIndex = active ? 0 : -1;
    });
    elements.minSeatsField.hidden = search.mode !== 'passenger';
    elements.maxPriceField.hidden = search.mode !== 'passenger';
    elements.vehicleField.hidden = search.mode === 'parcelOrders';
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
        mode: target.mode || 'passenger',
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
    const candidates = [
        { mode: 'passenger', load: () => services.searchTrips({ ...route, mode: 'passenger' }) },
        { mode: 'parcel', load: () => services.searchTrips({ ...route, mode: 'parcel' }) },
        { mode: 'cargo', load: () => services.searchCargo(route) }
    ];
    for (const candidate of candidates) {
        try {
            const result = await candidate.load();
            const item = result.items?.[0];
            if (!item?.departureAt) continue;
            const date = dateKeyInBishkek(item.departureAt);
            if (date) return { mode: candidate.mode, date };
        } catch {
            // A failure in one search mode must not block the other modes.
        }
    }
    return { mode: 'passenger', date: todayKey() };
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
    container.replaceChildren(...items.map(renderCard));
    translate(container);
    loadRatings(container);
}

async function loadHomeTrips() {
    renderState(elements.homeTrips, 'loading');
    try {
        const result = await services.searchTrips({ page: 0, size: 6, mode: 'passenger' });
        showHomeCards(elements.homeTrips, result.items || [], tripCard);
    } catch (error) {
        renderState(elements.homeTrips, 'error', {
            textKey: error?.code ? errorKey(error) : 'states.errorText',
            onRetry: loadHomeTrips
        });
    }
}

async function loadHomeCargo() {
    renderState(elements.homeCargo, 'loading');
    try {
        const result = await services.searchCargo({ page: 0, size: 6 });
        showHomeCards(elements.homeCargo, result.items || [], cargoCard);
    } catch (error) {
        renderState(elements.homeCargo, 'error', {
            textKey: error?.code ? errorKey(error) : 'states.errorText',
            onRetry: loadHomeCargo
        });
    }
}

async function loadHomeFreeTransports() {
    renderState(elements.homeFreeTransports, 'loading');
    try {
        const result = await services.searchFreeTransports({ page: 0, size: 6 });
        showHomeCards(elements.homeFreeTransports, result.items || [], freeTransportCard);
    } catch (error) {
        renderState(elements.homeFreeTransports, 'error', {
            textKey: error?.code ? errorKey(error) : 'states.errorText',
            onRetry: loadHomeFreeTransports
        });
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
        renderState(elements.homeDirections, 'error', {
            textKey: error?.code ? errorKey(error) : 'states.errorText',
            onRetry: loadHomeDirections
        });
    }
}

function loadHomeSections() {
    void loadHomeTrips();
    void loadHomeCargo();
    void loadHomeFreeTransports();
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
            ride.desiredPrice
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
const PUBLISH_TYPES = { freeTransport: 'free-transport', passenger: 'trip', parcel: 'trip', cargo: 'cargo', rides: 'ride' };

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
        params.fromLocalityKey = search.filters.from.localityKey;
        params.toLocalityKey = search.filters.to.localityKey;
        params.date = search.filters.date;
        if (search.filters.vehicleType) params.vehicleType = search.filters.vehicleType;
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
        const type = PUBLISH_TYPES[search.mode]
            || (search.mode === 'parcelOrders' ? 'parcel' : 'trip');

        return h('a', { class: 'sg-btn sg-btn--primary', href: `/create.html?type=${type}`, i18n: `feed.empty.publish.${type}` });
    }
    return h('button', { type: 'button', class: 'sg-btn sg-btn--outline', i18n: 'search.reset', on: { click: resetSearch } });
}

async function loadResults({ append = false } = {}) {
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

        elements.results.append(...data.items.map(render));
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
    const optional = search.mode === 'parcelOrders';
    const minSeats = search.mode === 'passenger' ? elements.minSeats.value.trim() : '';
    const maxPrice = search.mode === 'passenger' ? elements.maxPrice.value.trim() : '';

    if (!elements.from.value.trim()) {
        if (!optional) invalid('from', 'required');
    } else if (!from) invalid('from', 'choose_place');

    if (!elements.to.value.trim()) {
        if (!optional) invalid('to', 'required');
    } else if (!to) invalid('to', 'choose_place');

    if (!date) {
        if (!optional) invalid('date', 'required');
    } else if (date < todayKey()) invalid('date', 'must_be_future');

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

function clearSearchUrlState() {
    const params = new URLSearchParams(window.location.search);
    SEARCH_KEYS
        .forEach(key => params.delete(key));
    const query = params.toString();
    const target = `${window.location.pathname}${query ? `?${query}` : ''}`;
    const current = `${window.location.pathname}${window.location.search}`;
    if (target !== current || window.location.hash) history.pushState({ search: false }, '', target);
}

function resetSearch() {
    search.filters = null;
    search.mode = 'passenger';
    search.showResults = false;
    search.page = 0;
    search.loaded = 0;
    search.total = 0;
    search.token += 1;
    elements.form.reset();
    elements.from.place = null;
    elements.to.place = null;
    elements.form.elements.area.place = null;
    clearFieldErrors(elements.form);
    applyMode();
    updateDateShortcutState();
    elements.results.replaceChildren();
    elements.results.removeAttribute('aria-busy');
    elements.loadMore.hidden = true;
    clearSearchUrlState();
    resultsHeading();
    selectTab('feed');
    loadHomeSections();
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
            (search.mode === 'cargo' && filters.vehicleType) ||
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
            const next = MODES[(MODES.indexOf(search.mode) + step + MODES.length) % MODES.length];
            const target = document.querySelector(`[data-mode="${next}"]`);
            target.focus();
            target.click();
        });
    });
}

function restoreSearchFromUrl() {
    search.mode = 'passenger';
    search.filters = null;
    readUrlState();
    applyMode();
    fillFormFromFilters();
    clearFieldErrors(elements.form);
    resultsHeading();
    selectTab(window.location.hash === '#my' ? 'my' : 'feed');
    if (search.showResults) {
        loadResults();
    } else {
        elements.results.replaceChildren();
        elements.loadMore.hidden = true;
    }
}

function selectTab(tab) {
    const isMy = tab === 'my';
    document.querySelectorAll('[data-tab]').forEach(button => {
        const active = button.dataset.tab === tab;
        button.setAttribute('aria-selected', String(active));
        button.classList.toggle('is-active', active);
    });
    elements.panelFeed.hidden = isMy || !search.showResults;
    elements.panelMy.hidden = !isMy;
    syncMyHash();
    elements.homeSections.hidden = isMy || search.showResults;
    if (isMy) loadMy();
}

function isMyHash() {
    return window.location.hash === '#my' || window.location.hash === '#my-history';
}

function syncMyHash() {
    const hash = elements.panelMy.hidden ? '' : (myScope === 'history' ? '#my-history' : '#my');
    if (window.location.hash !== hash) history.replaceState(null, '', `${window.location.pathname}${window.location.search}${hash}`);
}

function applyMyScope() {
    document.querySelectorAll('[data-my-scope]').forEach(item => {
        const active = item.dataset.myScope === myScope;
        item.setAttribute('aria-selected', String(active));
        item.classList.toggle('is-active', active);
    });
}

function bindTabs() {
    document.querySelectorAll('[data-tab]').forEach(button => button.addEventListener('click', () => selectTab(button.dataset.tab)));
    document.querySelectorAll('[data-my-tab]').forEach(button => button.addEventListener('click', () => {
        myTab = button.dataset.myTab;
        document.querySelectorAll('[data-my-tab]').forEach(item => {
            const active = item.dataset.myTab === myTab;
            item.setAttribute('aria-selected', String(active));
            item.classList.toggle('is-active', active);
        });
        loadMy();
    }));
    document.querySelectorAll('[data-my-scope]').forEach(button => button.addEventListener('click', () => {
        if (myScope === button.dataset.myScope) return;
        myScope = button.dataset.myScope;
        applyMyScope();
        syncMyHash();
        loadMy();
    }));
    window.addEventListener('hashchange', () => {
        if (window.location.hash === '#my-history') myScope = 'history';
        else if (window.location.hash === '#my') myScope = 'active';
        applyMyScope();
        selectTab(isMyHash() ? 'my' : 'feed');
    });
}

function myRow({ kind, typeKey, status, route, departureAt, date, priceKey, price, note, href, reviews }) {
    return h('article', { class: 'sg-card my-row' },
        h('div', { class: 'my-row__status' }, statusBadge(kind, status), h('span', { class: 'sg-muted', i18n: typeKey })),
        h('div', { class: 'my-row__main' },
            routeTitle(route.from, route.to, 'h3', 'sg-route sg-route--sm'),
            h('p', { class: 'my-row__meta sg-muted' },
                icon('calendar', 0.8), date ? dateTimeEl(`${date}T12:00:00+06:00`, 'date') : dateTimeEl(departureAt),
                note ? h('span', { class: 'my-row__note', text: note }) : null)),
        h('div', { class: 'my-row__price' },
            price ? h('span', { class: 'sg-muted', i18n: priceKey }) : null,
            price ? moneyEl(price, 'strong') : h('span', { class: 'sg-muted', i18n: 'my.noPrice' })),
        h('a', { class: 'sg-btn sg-btn--outline sg-btn--sm my-row__open', href, i18n: 'my.open' }),
        reviews ? h('div', { class: 'my-row__reviews' }, reviews) : null);
}

function tripReviews(trip) {
    if (trip.status !== 'COMPLETED') return null;
    return participantReviews(async () => {
        const [passengers, parcels] = await Promise.all([
            loadAllPages(params => services.tripPassengerRequests(trip.id, params)),
            loadAllPages(params => services.tripParcelRequests(trip.id, params))
        ]);
        return [
            ...passengers.items.map(item => ({ type: 'passenger', id: item.id, state: item, recipient: item.passenger })),
            ...parcels.items.map(item => ({ type: 'parcel', id: item.id, state: item, recipient: item.sender }))
        ];
    });
}

function cargoReviews(cargo) {
    if (cargo.status !== 'COMPLETED') return null;
    return participantReviews(async () => {
        const offers = await loadAllPages(params => services.cargoOffers(cargo.id, params));
        return offers.items.filter(item => item.status === 'ACCEPTED')
            .map(item => ({ type: 'cargo', id: cargo.id, state: item, recipient: item.driver }));
    });
}

async function loadPublications() {
    const params = { scope: myScope };
    const [trips, cargo, parcels, rides, freeTransports] = await Promise.all([
        loadAllPages(services.myTrips, params),
        loadAllPages(services.myCargo, params),
        loadAllPages(services.myParcelOrders),
        loadAllPages(services.myRideRequests),
        loadAllPages(services.myFreeTransports, params)
    ]);
    const matchesScope = item => {
        const active = item.active || item.status === 'DRIVER_SELECTED';
        return params.scope === 'active' ? active : !active;
    };

    const rows = [
        ...freeTransports.items.map(item => ({ createdAt: item.createdAt, row: freeTransportMyRow(item) })),
        ...trips.items.map(trip => ({
            createdAt: trip.createdAt,
            row: myRow({
                kind: 'trip', typeKey: 'my.types.trip', status: trip.status, route: trip, departureAt: trip.departureAt,
                priceKey: 'my.pricePerPassenger', price: trip.pricePerPassenger,
                href: `/details.html?type=trip&id=${trip.id}`, reviews: tripReviews(trip)
            })
        })),
        ...cargo.items.map(item => ({
            createdAt: item.createdAt,
            row: myRow({
                kind: 'cargo', typeKey: 'my.types.cargo', status: item.status, route: item, departureAt: item.departureAt,
                priceKey: 'my.budget', price: item.budget, note: item.cargoType,
                href: `/details.html?type=cargo&id=${item.id}`, reviews: cargoReviews(item)
            })
        })),
        ...parcels.items.filter(matchesScope).map(item => ({
            createdAt: item.createdAt,
            row: myRow({
                kind: 'parcelOrder', typeKey: 'my.types.parcelOrder', status: item.status, route: item, date: item.date,
                priceKey: 'my.budget', price: item.budget, note: item.category,
                href: `/details.html?type=parcel&id=${item.id}`
            })
        })),
        ...rides.items.filter(matchesScope).map(ride => ({
            createdAt: ride.createdAt,
            row: myRow({
                kind: 'ride', typeKey: 'my.types.ride', status: ride.status, route: ride, departureAt: ride.departureAt,
                priceKey: 'my.pricePerPassenger', price: ride.desiredPrice,
                href: `/details.html?type=ride&id=${ride.id}`
            })
        }))
    ];

    return rows.sort((a, b) => (b.createdAt || '').localeCompare(a.createdAt || '')).map(item => item.row);
}
async function loadParents(ids, fetcher) {
    const unique = [...new Set(ids)];
    const entries = await Promise.all(unique.map(async id => [id, await fetcher(id)]));
    return new Map(entries);
}

async function loadRequests() {
    const params = { scope: myScope };
    const [passenger, parcels, offers, rideOffers, parcelOffers, freeRequests] = await Promise.all([
        loadAllPages(services.myPassengerRequests, params),
        loadAllPages(services.myParcelRequests, params),
        loadAllPages(services.myCargoOffers, params),
        loadAllPages(services.myRideOffers, params),
        loadAllPages(services.myParcelOffers, params),
        loadAllPages(services.myFreeTransportRequests, params)
    ]);

    const [trips, cargo, rideRequests, parcelOrders, freeTransports] = await Promise.all([
        loadParents([...passenger.items, ...parcels.items].map(item => item.tripId), services.getTrip),
        loadParents(offers.items.map(item => item.cargoRequestId), services.getCargo),
        loadParents(rideOffers.items.map(item => item.rideRequestId), services.getRideRequest),
        loadParents(parcelOffers.items.map(item => item.parcelOrderId), services.getParcelOrder),
        loadParents(freeRequests.items.map(item => item.freeTransportId), services.getFreeTransport)
    ]);
    const rows = freeRequests.items.map(item => ({
        createdAt: item.createdAt,
        row: freeTransportRequestMyRow(item, freeTransports.get(item.freeTransportId), account)
    }));
    for (const item of passenger.items) {
        const trip = trips.get(item.tripId);
        if (!trip) continue;
        rows.push({ createdAt: item.createdAt, row: myRow({
                kind: 'passenger', typeKey: 'my.types.passenger', status: item.status, route: trip, departureAt: trip.departureAt,
                priceKey: 'my.price', price: item.agreedPrice || trip.pricePerPassenger, note: trip.driver.name,
                href: `/details.html?type=trip&id=${trip.id}`,
                reviews: reviewWidget('passenger', item.id, item, trip.driver)
            }) });
    }
    for (const item of parcels.items) {
        const trip = trips.get(item.tripId);
        if (!trip) continue;
        rows.push({ createdAt: item.createdAt, row: myRow({
                kind: 'parcel', typeKey: 'my.types.parcel', status: item.status, route: trip, departureAt: trip.departureAt,
                priceKey: 'my.price', price: item.price, note: item.description,
                href: `/details.html?type=trip&id=${trip.id}`,
                reviews: reviewWidget('parcel', item.id, item, trip.driver)
            }) });
    }
    for (const item of offers.items) {
        const parent = cargo.get(item.cargoRequestId);
        if (!parent) continue;
        rows.push({ createdAt: item.createdAt, row: myRow({
                kind: 'offer', typeKey: 'my.types.offer', status: item.status, route: parent, departureAt: parent.departureAt,
                priceKey: 'my.offeredPrice', price: item.price, note: parent.cargoType,
                href: `/details.html?type=cargo&id=${parent.id}`,
                reviews: item.status === 'ACCEPTED' ? reviewWidget('cargo', parent.id, item, parent.client) : null
            }) });
    }




    for (const item of rideOffers.items) {
        const parent = rideRequests.get(item.rideRequestId);
        if (!parent) continue;

        rows.push({
            createdAt: item.createdAt,
            row: myRow({
                kind: 'offer',
                typeKey: 'my.types.rideOffer',
                status: item.status,
                route: parent,
                departureAt: parent.departureAt,
                priceKey: 'my.offeredPrice',
                price: item.price,
                note: item.comment || parent.passenger?.name,
                href: `/details.html?type=ride&id=${parent.id}`
            })
        });
    }

    for (const item of parcelOffers.items) {
        const parent = parcelOrders.get(item.parcelOrderId);
        if (!parent) continue;

        rows.push({
            createdAt: item.createdAt,
            row: myRow({
                kind: 'parcelOffer',
                typeKey: 'my.types.parcelOffer',
                status: item.status,
                route: parent,
                date: parent.date,
                priceKey: 'my.offeredPrice',
                price: item.price,
                note: parent.description,
                href: `/details.html?type=parcel&id=${parent.id}`
            })
        });
    }
    return rows.sort((a, b) => b.createdAt.localeCompare(a.createdAt)).map(item => item.row);
}

async function loadMy() {
    const token = ++myToken;
    if (!account) {
        renderState(elements.myList, 'empty', {
            icon: 'lock', titleKey: 'my.guestTitle', textKey: 'my.guestText',
            action: h('a', { class: 'sg-btn sg-btn--primary', href: loginHref(), i18n: 'nav.login' })
        });
        return;
    }
    renderState(elements.myList, 'loading');
    try {
        const rows = myTab === 'publications' ? await loadPublications() : await loadRequests();
        if (token !== myToken) return;
        elements.myList.removeAttribute('aria-busy');
        if (!rows.length && myScope === 'history') {
            renderState(elements.myList, 'empty', {
                icon: 'history',
                titleKey: myTab === 'publications' ? 'my.empty.historyPublicationsTitle' : 'my.empty.historyRequestsTitle',
                textKey: 'my.empty.historyText'
            });
            return;
        }
        if (!rows.length) {
            const publications = myTab === 'publications';
            renderState(elements.myList, 'empty', {
                icon: 'list',
                titleKey: publications ? 'my.empty.publicationsTitle' : 'my.empty.requestsTitle',
                textKey: publications ? 'my.empty.publicationsText' : 'my.empty.requestsText',
                action: publications
                    ? h('a', { class: 'sg-btn sg-btn--primary', href: '/create.html?type=trip', i18n: 'nav.publish' })
                    : h('button', { type: 'button', class: 'sg-btn sg-btn--outline', i18n: 'my.goToFeed', on: { click: () => selectTab('feed') } })
            });
            return;
        }
        elements.myList.replaceChildren(...rows);
        mountReviews(elements.myList);
        translate(elements.myList);
    } catch (error) {
        if (token !== myToken) return;
        renderState(elements.myList, 'error', { textKey: 'states.errorText', onRetry: loadMy });
    }
}

document.addEventListener('sapargo:language', () => {
    translate(document);
    refreshVehicleOptions();

    if (search.filters) resultsHeading();
});

async function start() {
    readUrlState();
    account = await initPage({ active: isMyHash() ? 'my' : 'home' });
    applyMode();
    fillFormFromFilters();
    bindSearch();
    bindTabs();
    resultsHeading();
    document.querySelector('[data-my-tab="publications"]').classList.add('is-active');
    applyMyScope();

    const myPage = isMyHash();
    selectTab(myPage ? 'my' : 'feed');

    if (!myPage) {
        if (search.showResults) {
            loadResults();
        } else {
            loadHomeSections();
        }
    }
}

start();
