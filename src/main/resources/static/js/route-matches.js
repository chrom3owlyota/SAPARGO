import { services } from './services.js';
import { translate } from './i18n.js';
import { h, dateTimeEl, moneyEl, formatNumber, renderState } from './ui.js';

function item(href, ...rows) {
    return h('li', { class: 'details-item route-matches__item' },
        h('div', { class: 'details-item__head' },
            h('div', { class: 'route-matches__info' }, ...rows),
            h('a', { class: 'sg-btn sg-btn--outline sg-btn--sm', href, i18n: 'routeMatches.open' })));
}

function line(...children) {
    return h('p', { class: 'route-matches__line' }, ...children);
}

function author(user) {
    return h('span', { class: 'sg-muted', text: user.name });
}

function rideItem(ride) {
    return item(`/details.html?type=ride&id=${encodeURIComponent(ride.id)}`,
        line(h('strong', {}, dateTimeEl(ride.departureAt)), author(ride.passenger)),
        line(h('span', { i18n: 'card.passengers', i18nParams: { count: ride.passengers } }),
            h('span', { i18n: ride.baggage ? 'card.withBaggage' : 'card.noBaggage' })),
        line(ride.desiredPrice
            ? h('span', {}, moneyEl(ride.desiredPrice, 'strong'), ' ', h('span', { i18n: 'card.perPassenger' }))
            : h('span', { class: 'sg-muted', i18n: 'card.priceNotSet' })));
}

function parcelItem(order) {
    return item(`/details.html?type=parcel&id=${encodeURIComponent(order.id)}`,
        line(h('strong', {}, dateTimeEl(`${order.date}T12:00:00+06:00`, 'date')), author(order.sender)),
        line(h('span', { i18n: `parcelCategory.${order.category}` }),
            h('span', { i18n: 'card.weight', i18nParams: { weight: formatNumber(order.weightKg, 3) } })),
        line(h('span', { i18n: 'card.budget' }), moneyEl(order.budget, 'strong')));
}

function cargoItem(cargo) {
    return item(`/details.html?type=cargo&id=${encodeURIComponent(cargo.id)}`,
        line(h('strong', {}, dateTimeEl(cargo.departureAt)), author(cargo.client)),
        line(h('span', { text: cargo.cargoType }),
            h('span', { i18n: 'card.weight', i18nParams: { weight: formatNumber(cargo.weightKg, 3) } })),
        line(h('span', { i18n: 'card.budget' }), moneyEl(cargo.budget, 'strong')));
}

function group(titleKey, items, render, emptyKey) {
    return h('section', { class: 'route-matches__group' },
        h('h3', { class: 'route-matches__title' },
            h('span', { i18n: titleKey }),
            h('span', { class: 'route-matches__count', text: String(items.length) })),
        items.length
            ? h('ul', { class: 'details-list' }, items.map(render))
            : h('p', { class: 'details-hint', i18n: emptyKey }));
}

function groups(trip, matches) {
    return [
        group('routeMatches.rides', matches.rideRequests, rideItem,
            matches.availableSeats > 0 ? 'routeMatches.emptyRides' : 'routeMatches.noSeats'),
        group('routeMatches.parcels', matches.parcelOrders, parcelItem,
            trip.allowsParcels ? 'routeMatches.emptyParcels' : 'routeMatches.parcelsOff'),
        group('routeMatches.cargo', matches.cargoRequests, cargoItem, 'routeMatches.emptyCargo')
    ];
}

async function load(trip, body) {
    try {
        const matches = await services.tripMatches(trip.id);
        body.removeAttribute('aria-busy');
        body.replaceChildren(...groups(trip, matches));
    } catch (error) {
        renderState(body, 'error', {
            textKey: error.status === 409 ? 'routeMatches.closed' : 'states.errorText',
            onRetry: error.status === 409 ? null : () => retry(trip, body)
        });
    }
    translate(body);
}

async function retry(trip, body) {
    renderState(body, 'loading');
    translate(body);
    await load(trip, body);
}

export function renderRouteMatches(trip) {
    if (!trip.acceptingRequests) return null;
    const body = h('div', { class: 'route-matches__body', 'aria-live': 'polite' });
    const panel = h('section', { class: 'sg-card details-panel route-matches', 'aria-labelledby': 'route-matches-title' },
        h('h2', { class: 'details-panel__title', id: 'route-matches-title', i18n: 'routeMatches.title' }),
        h('p', { class: 'details-hint', i18n: 'routeMatches.hint' }),
        body);
    renderState(body, 'loading');
    translate(panel);
    void load(trip, body);
    return panel;
}
