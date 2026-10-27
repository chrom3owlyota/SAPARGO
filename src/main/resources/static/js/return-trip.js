import { services } from './services.js';
import { translate } from './i18n.js';
import { h, icon, dateTimeEl, routeTitle, renderState, todayKey, addDaysKey } from './ui.js';

const WINDOW_DAYS = 3;
const PAGE_SIZE = 50;
const CARGO_VEHICLES = ['PORTER', 'GAZELLE', 'TRUCK'];

function dayOf(item) {
    return item.kind === 'parcel' ? item.data.date : item.data.departureAt.slice(0, 10);
}

function sortTime(item) {
    return item.kind === 'parcel' ? `${item.data.date}T00:00` : item.data.departureAt;
}

function authorId(item) {
    if (item.kind === 'ride') return item.data.passenger?.id;
    if (item.kind === 'parcel') return item.data.sender?.id;
    return item.data.client?.id;
}

function detailsHref(item) {
    return `/details.html?type=${item.kind}&id=${item.data.id}`;
}

function itemMeta(item) {
    if (item.kind === 'ride') {
        return h('span', { i18n: 'card.passengers', i18nParams: { count: item.data.passengers } });
    }
    if (item.kind === 'parcel') {
        return h('span', { i18n: `parcelCategory.${item.data.category}` });
    }
    return h('span', { text: item.data.cargoType });
}

function itemDate(item) {
    if (item.kind === 'parcel') return dateTimeEl(`${item.data.date}T12:00:00+06:00`, 'date');
    return dateTimeEl(item.data.departureAt);
}

function itemCard(item, originKey) {
    const back = item.data.to?.localityKey === originKey;
    return h('li', { class: 'details-item' },
        h('div', { class: 'details-item__head' },
            h('span', { class: 'sg-chip', i18n: `returnTrip.types.${item.kind}` }),
            back ? h('span', { class: 'sg-chip sg-chip--dark', i18n: 'returnTrip.back' }) : null),
        routeTitle(item.data.from, item.data.to, 'p', 'sg-route sg-route--sm'),
        h('p', { class: 'details-item__text sg-muted' }, icon('calendar', 0.85), ' ', itemDate(item), ' · ', itemMeta(item)),
        h('a', { class: 'sg-btn sg-btn--outline sg-btn--sm', href: detailsHref(item), i18n: 'returnTrip.open' }));
}

async function loadOrders({ destinationKey, vehicleType }) {
    const params = { fromLocalityKey: destinationKey, page: 0, size: PAGE_SIZE };
    const withCargo = CARGO_VEHICLES.includes(vehicleType);
    const [rides, parcels, cargo] = await Promise.all([
        services.searchRideRequests(params),
        services.searchParcelOrders(params),
        withCargo ? services.searchCargo({ ...params, vehicleType }) : Promise.resolve({ items: [] })
    ]);
    return [
        ...rides.items.map(data => ({ kind: 'ride', data })),
        ...parcels.items.map(data => ({ kind: 'parcel', data })),
        ...cargo.items.map(data => ({ kind: 'cargo', data }))
    ];
}

export function selectReturnOrders(items, { originKey, accountId, today }) {
    const lastDay = addDaysKey(today, WINDOW_DAYS - 1);
    return items
        .filter(item => authorId(item) !== accountId)
        .filter(item => {
            const day = dayOf(item);
            return day >= today && day <= lastDay;
        })
        .sort((a, b) => {
            const backA = a.data.to?.localityKey === originKey ? 0 : 1;
            const backB = b.data.to?.localityKey === originKey ? 0 : 1;
            if (backA !== backB) return backA - backB;
            return sortTime(a).localeCompare(sortTime(b));
        });
}

async function fill(body, options) {
    renderState(body, 'loading');
    try {
        const items = selectReturnOrders(await loadOrders(options), {
            originKey: options.originKey,
            accountId: options.accountId,
            today: todayKey()
        });
        if (!items.length) {
            renderState(body, 'empty', {
                icon: 'refresh',
                titleKey: 'returnTrip.emptyTitle',
                textKey: 'returnTrip.emptyText',
                action: h('a', { class: 'sg-btn sg-btn--outline', href: '/?view=search', i18n: 'returnTrip.toSearch' })
            });
        } else {
            body.replaceChildren(h('ul', { class: 'details-list' }, ...items.map(item => itemCard(item, options.originKey))));
            body.removeAttribute('aria-busy');
        }
    } catch (error) {
        renderState(body, 'error', {
            titleKey: 'returnTrip.errorTitle',
            onRetry: () => fill(body, options)
        });
    }
    translate(body);
}

export function returnTripBlock({ from, to, account }) {
    if (!account || !to?.localityKey) return null;
    const body = h('div', { class: 'return-trip__body' });
    const block = h('section', { class: 'sg-card details-panel return-trip' },
        h('h2', { class: 'details-panel__title', i18n: 'returnTrip.title' }),
        h('p', { class: 'sg-muted', i18n: 'returnTrip.lead', i18nParams: { place: to.localityName || to.label, days: WINDOW_DAYS } }),
        body);
    fill(body, {
        destinationKey: to.localityKey,
        originKey: from?.localityKey,
        accountId: account.id,
        vehicleType: account.vehicle?.type
    });
    return block;
}