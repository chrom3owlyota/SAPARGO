import { ratingBadge, loadRatings, reviewWidget, mountReviews } from './reviews.js';
import { initPage, setAccount, loginHref } from './layout.js';
import { showSavedRoute } from './map.js';
import { renderParcelOffers } from './parcel-offers.js';
import { services, loadAllPages } from './services.js';
import { setText, translate } from './i18n.js';
import {
    h, icon, avatar, dateTimeEl, moneyEl, statusBadge, routeTitle, renderState, notify, notifyError,
    confirmAction, runBusy, clearFieldErrors, showFieldError, handleFormError, normalizePhone, isValidPhone,
    readQuery, stepper, bindStepper, formatNumber, append
} from './ui.js';

const ACTIVE_PASSENGER = ['PENDING', 'CONFIRMED'];
const ACTIVE_PARCEL = ['WAITING_PRICE', 'PRICE_OFFERED', 'CONFIRMED'];
const ACTIVE_OFFER = ['PENDING', 'ACCEPTED'];

const root = document.getElementById('details-root');
const notice = document.getElementById('details-notice');
const query = readQuery();

const TYPES = ['trip', 'cargo', 'parcel', 'ride'];
const type = TYPES.includes(query.get('type')) ? query.get('type') : 'trip';

const id = query.get('id') || '';

let account = null;
let loadToken = 0;

function moneyValid(value) {
    return /^\d{1,10}(\.\d{1,2})?$/.test(value);
}

function section(titleKey, ...children) {
    return h('section', { class: 'sg-card details-panel' },
        titleKey ? h('h2', { class: 'details-panel__title', i18n: titleKey }) : null,
        ...children);
}

function infoRow(labelKey, value) {
    return h('div', { class: 'details-info__row' },
        h('dt', { i18n: labelKey }),
        h('dd', {}, value));
}

function yesNo(value) {
    return h('span', { i18n: value ? 'common.yes' : 'common.no' });
}

function hint(key, params, tone = '') {
    return h('p', { class: `details-hint ${tone}`, i18n: key, i18nParams: params });
}

function personRow(user, extra) {
    const name = h('a', { class: 'details-person__name', href: `/user.html?id=${encodeURIComponent(user.id)}` },
        h('strong', { text: user.name }));
    return h('div', { class: 'details-person' }, avatar(user.name), h('div', {}, name, ratingBadge(user), extra || null));
}

function actionButton(labelKey, variant, handler, { confirmKey, successKey, block = false } = {}) {
    const button = h('button', { type: 'button', class: `sg-btn sg-btn--${variant} sg-btn--sm${block ? ' sg-btn--block' : ''}` }, h('span', { i18n: labelKey }));
    button.addEventListener('click', async () => {
        if (confirmKey && !(await confirmAction(confirmKey))) return;
        await runBusy(button, async () => {
            try {
                await handler();
                if (successKey) notify(successKey);
                await reload();
            } catch (error) {
                if (error.silent) return;
                notifyError(error);
                if (error.status === 409 || error.status === 403) await reload();
            }
        });
    });
    return button;
}

function contactsButton(loader) {
    const slot = h('div', { class: 'details-contacts' });
    const button = h('button', { type: 'button', class: 'sg-btn sg-btn--outline sg-btn--sm' }, icon('receiver', 0.85), h('span', { i18n: 'details.contacts.show' }));
    button.addEventListener('click', () => runBusy(button, async () => {
        try {
            const contacts = await loader();
            const other = contacts.client.id === account.id ? contacts.driver : contacts.client;
            const roleKey = contacts.client.id === account.id ? 'details.contacts.driver' : 'details.contacts.client';
            slot.replaceChildren(h('dl', { class: 'details-contacts__list' },
                h('div', {}, h('dt', { i18n: roleKey }), h('dd', { text: other.name })),
                h('div', {}, h('dt', { i18n: 'fields.phone' }), h('dd', {}, other.phone ? h('a', { href: `tel:${other.phone}`, text: other.phone }) : '—')),
                contacts.licensePlate ? h('div', {}, h('dt', { i18n: 'vehicle.fields.licensePlate' }), h('dd', { text: contacts.licensePlate })) : null));
            translate(slot);
        } catch (error) {
            notifyError(error);
        }
    }));
    slot.append(button);
    return slot;
}

async function requestPhone() {
    if (account.phone) return true;
    const modalElement = document.getElementById('phone-modal');
    const form = document.getElementById('phone-form');
    const modal = window.UIkit.modal(modalElement);
    clearFieldErrors(form);
    return new Promise(resolve => {
        let saved = false;
        const onSubmit = async event => {
            event.preventDefault();
            const button = form.querySelector('[type="submit"]');
            clearFieldErrors(form);
            const phone = normalizePhone(form.elements.phone.value);
            if (!phone) return showFieldError(form, 'phone', 'required');
            if (!isValidPhone(phone)) return showFieldError(form, 'phone', 'invalid_phone');
            await runBusy(button, async () => {
                try {
                    account = await services.updatePhone(phone);
                    setAccount(account);
                    saved = true;
                    notify('phone.saved');
                    modal.hide();
                } catch (error) {
                    handleFormError(form, error);
                }
            });
            return undefined;
        };
        const onHidden = () => {
            form.removeEventListener('submit', onSubmit);
            modalElement.removeEventListener('hidden', onHidden);
            resolve(saved);
        };
        form.addEventListener('submit', onSubmit);
        modalElement.addEventListener('hidden', onHidden);
        modal.show().then(() => form.elements.phone.focus());
    });
}

function withPhone(handler) {
    return async () => {
        if (!(await requestPhone())) throw Object.assign(new Error('phone_required'), { code: 'phone_cancelled', silent: true });
        return handler();
    };
}

function guestPanel(textKey) {
    return section(null,
        hint(textKey),
        h('a', { class: 'sg-btn sg-btn--primary sg-btn--block', href: loginHref(), i18n: 'nav.login' }));
}

function tripHeader(trip, isAuthor) {
    return h('div', { class: 'details-head' },
        h('div', { class: 'details-head__chips' },
            h('span', { class: 'sg-chip', i18n: 'card.trip' }),
            statusBadge('trip', trip.status),
            isAuthor ? h('span', { class: 'sg-chip sg-chip--dark', i18n: 'details.yours' }) : null),
        routeTitle(trip.from, trip.to, 'h1', 'sg-route details-head__route'),
        h('p', { class: 'details-head__meta sg-muted' }, icon('calendar', 0.85), dateTimeEl(trip.departureAt)));
}

let disposeRoute = null;
function mapBlock(from, to) {
    const container = h('div', { class: 'details-map' });
    container.routePoints = { from, to };
    return container;
}
function unmountRoute() {
    disposeRoute?.();
    disposeRoute = null;
}
function mountRoute() {
    unmountRoute();
    const container = root.querySelector('.details-map');
    if (container) disposeRoute = showSavedRoute(container, container.routePoints.from, container.routePoints.to);
}

function tripInfo(trip) {
    const vehicle = trip.vehicle;
    return h('dl', { class: 'details-info' },
        infoRow('search.from', h('span', { text: trip.from.label })),
        infoRow('search.to', h('span', { text: trip.to.label })),
        infoRow('details.departure', dateTimeEl(trip.departureAt)),
        infoRow('details.vehicle', h('span', {}, `${vehicle.brand} ${vehicle.model}, ${vehicle.color} · `, h('span', { i18n: `vehicleType.${vehicle.type}` }))),
        infoRow('details.seats', trip.offeredSeats > 0
            ? h('span', { i18n: 'details.seatsOf', i18nParams: { available: trip.availableSeats, offered: trip.offeredSeats } })
            : h('span', { i18n: 'card.parcelsOnly' })),
        infoRow('fields.pricePerPassenger', trip.pricePerPassenger ? moneyEl(trip.pricePerPassenger) : h('span', { text: '—' })),
        infoRow('fields.allowsBaggage', yesNo(trip.allowsBaggage)),
        infoRow('fields.allowsParcels', yesNo(trip.allowsParcels)),
        infoRow('fields.allowsSmallCargo', yesNo(trip.allowsSmallCargo)),
        infoRow('fields.allowsPickupAtAddress', yesNo(trip.allowsPickupAtAddress)),
        trip.pickupArea ? infoRow('fields.pickupArea', h('span', { text: trip.pickupArea })) : null);
}

function closedHint(open, status) {
    if (open) return null;
    if (status === 'PUBLISHED' || status === 'OPEN') return hint('details.closedByTime', null, 'is-warning');
    return hint(`details.closedByStatus.${status}`, null, 'is-warning');
}

function passengerPanel(trip, requests) {
    const mine = requests.filter(item => item.tripId === trip.id);
    const active = mine.find(item => ACTIVE_PASSENGER.includes(item.status));
    const panel = section('details.passenger.title',
        trip.offeredSeats > 0 ? h('p', { class: 'details-price' }, moneyEl(trip.pricePerPassenger, 'strong'), h('span', { class: 'sg-muted', i18n: 'details.passenger.perSeat' })) : null);
    if (active) {
        append(panel,
            h('div', { class: 'details-status' }, statusBadge('passenger', active.status), hint(`details.passenger.status.${active.status}`)),
            active.status === 'CONFIRMED' ? contactsButton(() => services.passengerContacts(active.id)) : null,
            actionButton('details.passenger.cancel', 'danger', () => services.cancelPassenger(active.id),
                { confirmKey: 'details.passenger.cancelConfirm', successKey: 'details.passenger.cancelled', block: true }));
        return panel;
    }
    const last = mine[0];
    if (last) append(panel, h('div', { class: 'details-status' }, statusBadge('passenger', last.status), hint(`details.passenger.status.${last.status}`)));
    if (last?.status === 'COMPLETED') append(panel, reviewWidget('passenger', last.id, last, trip.driver));
    if (trip.offeredSeats === 0) {
        append(panel, hint('details.passenger.noPassengers'));
    } else if (!trip.acceptingRequests) {
        append(panel, closedHint(false, trip.status));
    } else if (trip.availableSeats === 0) {
        append(panel, hint('details.passenger.noSeats', null, 'is-warning'));
    } else {
        append(panel,
            hint('details.passenger.howItWorks'),
            actionButton('details.passenger.send', 'primary', withPhone(() => services.sendPassengerRequest(trip.id)),
                { successKey: 'details.passenger.sent', block: true }));
    }
    return panel;
}

function parcelItem(parcel, { asDriver, driver }) {
    const actions = h('div', { class: 'details-item__actions' });
    if (asDriver && parcel.status === 'WAITING_PRICE') {
        const form = h('form', { class: 'details-inline-form', novalidate: true },
            h('div', { class: 'sg-field' },
                h('label', { class: 'sg-label', for: `quote-${parcel.id}`, i18n: 'details.parcel.priceLabel' }),
                h('input', { class: 'sg-input', id: `quote-${parcel.id}`, name: 'price', type: 'number', inputmode: 'decimal', min: '0', step: '0.01', 'data-keep': `quote-${parcel.id}`, 'data-i18n-placeholder': 'details.parcel.pricePlaceholder' })),
            h('button', { type: 'submit', class: 'sg-btn sg-btn--primary sg-btn--sm' }, h('span', { i18n: 'details.parcel.quote' })));
        form.addEventListener('submit', event => submitInline(event, form, () => {
            const price = form.elements.price.value.trim();
            if (!price) return { errors: { price: 'required' } };
            if (!moneyValid(price)) return { errors: { price: 'invalid_money' } };
            return { action: () => services.quoteParcel(parcel.id, price), successKey: 'details.parcel.quoted' };
        }));
        append(actions, form, actionButton('details.parcel.reject', 'danger', () => services.rejectParcel(parcel.id),
            { confirmKey: 'details.parcel.rejectConfirm', successKey: 'details.parcel.rejected' }));
    }
    if (!asDriver && parcel.status === 'PRICE_OFFERED') {
        append(actions,
            actionButton('details.parcel.accept', 'primary', () => services.acceptParcel(parcel.id), { successKey: 'details.parcel.accepted' }),
            actionButton('details.parcel.decline', 'danger', () => services.rejectParcel(parcel.id),
                { confirmKey: 'details.parcel.declineConfirm', successKey: 'details.parcel.declined' }));
    }
    if (parcel.status === 'CONFIRMED') append(actions, contactsButton(() => services.parcelContacts(parcel.id)));
    if (asDriver ? parcel.status === 'CONFIRMED' : ACTIVE_PARCEL.includes(parcel.status)) {
        append(actions, actionButton('details.parcel.cancel', 'outline', () => services.cancelParcel(parcel.id),
            { confirmKey: 'details.parcel.cancelConfirm', successKey: 'details.parcel.cancelled' }));
    }
    if (parcel.status === 'COMPLETED') append(actions, reviewWidget('parcel', parcel.id, parcel, asDriver ? parcel.sender : driver));
    return h('li', { class: 'details-item' },
        h('div', { class: 'details-item__head' },
            asDriver ? personRow(parcel.sender) : h('span', { class: 'sg-muted', i18n: 'details.parcel.yourRequest' }),
            statusBadge('parcel', parcel.status)),
        h('p', { class: 'details-item__text', text: parcel.description }),
        parcel.price ? h('p', { class: 'details-item__price' }, h('span', { class: 'sg-muted', i18n: 'details.parcel.price' }), ' ', moneyEl(parcel.price, 'strong')) : null,
        hint(`details.parcel.status.${asDriver ? 'driver' : 'sender'}.${parcel.status}`),
        actions.childElementCount ? actions : null);
}

function parcelPanel(trip, parcels) {
    const mine = parcels.filter(item => item.tripId === trip.id);
    const panel = section('details.parcel.title');
    if (mine.length) append(panel, h('ul', { class: 'details-list' }, mine.map(parcel => parcelItem(parcel, { asDriver: false, driver: trip.driver }))));
    const hasActive = mine.some(item => ACTIVE_PARCEL.includes(item.status));
    if (!trip.acceptingRequests) {
        if (!mine.length) append(panel, closedHint(false, trip.status));
        return panel;
    }
    if (hasActive) return panel;
    const form = h('form', { class: 'sg-form', novalidate: true },
        h('div', { class: 'sg-field' },
            h('label', { class: 'sg-label', for: 'parcel-description', i18n: 'details.parcel.descriptionLabel' }),
            h('textarea', { class: 'sg-textarea', id: 'parcel-description', name: 'description', maxlength: '1000', 'data-keep': 'parcel-description', 'data-i18n-placeholder': 'details.parcel.descriptionPlaceholder' }),
            hint('details.parcel.descriptionHint')),
        h('button', { type: 'submit', class: 'sg-btn sg-btn--primary sg-btn--block' }, h('span', { i18n: 'details.parcel.send' })));
    form.addEventListener('submit', event => submitInline(event, form, () => {
        const description = form.elements.description.value.trim();
        if (!description) return { errors: { description: 'required' } };
        return { action: withPhone(() => services.sendParcelRequest(trip.id, description)), successKey: 'details.parcel.sent' };
    }));
    append(panel, form);
    return panel;
}

async function submitInline(event, form, prepare) {
    event.preventDefault();
    const button = form.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(form);
    const { errors, action, successKey } = prepare();
    if (errors) {
        Object.entries(errors).forEach(([name, code]) => showFieldError(form, name, code));
        form.querySelector('[aria-invalid="true"]')?.focus();
        return;
    }
    await runBusy(button, async () => {
        try {
            await action();
            notify(successKey);
            form.querySelectorAll('[data-keep]').forEach(control => {
                control.value = '';
            });
            await reload();
        } catch (error) {
            if (error.silent) return;
            handleFormError(form, error);
            if (error.status === 409) notifyError(error);
        }
    });
}

function driverPassengerList(trip, requests) {
    const panel = section('details.manage.passengersTitle');
    if (!requests.length) {
        append(panel, hint('details.manage.noPassengers'));
        return panel;
    }
    append(panel, h('ul', { class: 'details-list' }, requests.map(request => {
        const actions = h('div', { class: 'details-item__actions' });
        if (request.status === 'PENDING' && trip.acceptingRequests) {
            append(actions,
                actionButton('details.manage.confirm', 'primary', () => services.confirmPassenger(request.id), { successKey: 'details.manage.confirmed' }),
                actionButton('details.manage.reject', 'danger', () => services.rejectPassenger(request.id),
                    { confirmKey: 'details.manage.rejectConfirm', successKey: 'details.manage.rejected' }));
        }
        if (request.status === 'CONFIRMED') {
            append(actions, contactsButton(() => services.passengerContacts(request.id)),
                actionButton('details.manage.cancelPassenger', 'outline', () => services.cancelPassenger(request.id),
                    { confirmKey: 'details.manage.cancelPassengerConfirm', successKey: 'details.manage.passengerCancelled' }));
        }
        if (request.status === 'COMPLETED') append(actions, reviewWidget('passenger', request.id, request, request.passenger));
        return h('li', { class: 'details-item' },
            h('div', { class: 'details-item__head' },
                personRow(request.passenger, h('span', { class: 'sg-muted details-person__sub' }, h('span', { i18n: 'details.manage.requestedAt' }), ' ', dateTimeEl(request.createdAt))),
                statusBadge('passenger', request.status)),
            actions.childElementCount ? actions : null);
    })));
    return panel;
}

function driverParcelList(trip, parcels) {
    const panel = section('details.manage.parcelsTitle');
    if (!parcels.length) {
        append(panel, hint('details.manage.noParcels'));
        return panel;
    }
    append(panel, h('ul', { class: 'details-list' }, parcels.map(parcel => parcelItem(parcel, { asDriver: true }))));
    return panel;
}

function manageTripPanel(trip) {
    const panel = section('details.manage.title');
    const open = trip.status === 'PUBLISHED';
    if (open && trip.acceptingRequests) {
        const confirmed = trip.offeredSeats - trip.availableSeats;
        const max = trip.pricePerPassenger ? trip.vehicle.passengerCapacity : 0;
        const control = stepper({ name: 'offeredSeats', id: 'manage-seats', value: trip.offeredSeats, min: confirmed, max, labelKey: 'fields.offeredSeats' });
        const form = h('form', { class: 'details-seats', novalidate: true },
            h('div', { class: 'sg-field' },
                h('label', { class: 'sg-label', for: 'manage-seats', i18n: 'fields.offeredSeats' }),
                control,
                hint('details.manage.seatsHint', { confirmed, capacity: trip.vehicle.passengerCapacity })),
            h('button', { type: 'submit', class: 'sg-btn sg-btn--outline sg-btn--sm' }, h('span', { i18n: 'details.manage.saveSeats' })));
        bindStepper(control);
        form.addEventListener('submit', event => submitInline(event, form, () => {
            const seats = Number(form.elements.offeredSeats.value);
            if (seats === trip.offeredSeats) return { errors: { offeredSeats: 'unchanged' } };
            return { action: () => services.updateSeats(trip.id, seats), successKey: 'details.manage.seatsSaved' };
        }));
        append(panel, form);
    } else {
        append(panel, closedHint(false, trip.status));
    }
    if (open) {
        append(panel, h('div', { class: 'details-panel__actions' },
            actionButton('details.manage.complete', 'dark', () => services.completeTrip(trip.id),
                { confirmKey: 'details.manage.completeConfirm', successKey: 'details.manage.completed', block: true }),
            actionButton('details.manage.cancelTrip', 'danger', () => services.cancelTrip(trip.id),
                { confirmKey: 'details.manage.cancelTripConfirm', successKey: 'details.manage.tripCancelled', block: true })));
    }
    return panel;
}

async function renderTrip(trip) {
    const isAuthor = account && trip.driver.id === account.id;
    const main = h('div', { class: 'details-main' },
        h('article', { class: 'sg-card details-card' }, tripHeader(trip, isAuthor), mapBlock(trip.from, trip.to), tripInfo(trip)),
        trip.comment ? section('details.driverComment', h('p', { class: 'details-comment', text: trip.comment })) : null);
    const aside = h('aside', { class: 'details-aside' });

    if (isAuthor) {
        const [passengers, parcels] = await Promise.all([
            loadAllPages(params => services.tripPassengerRequests(trip.id, params)),
            loadAllPages(params => services.tripParcelRequests(trip.id, params))
        ]);
        append(aside, manageTripPanel(trip));
        append(main, driverPassengerList(trip, passengers.items));
        if (trip.allowsParcels || parcels.items.length) append(main, driverParcelList(trip, parcels.items));
    } else if (!account) {
        append(aside, guestPanel('details.guest.trip'));
    } else {
        const [passengers, parcels] = await Promise.all([
            loadAllPages(services.myPassengerRequests),
            trip.allowsParcels ? loadAllPages(services.myParcelRequests) : Promise.resolve({ items: [] })
        ]);
        append(aside, passengerPanel(trip, passengers.items));
        const myParcels = parcels.items.filter(item => item.tripId === trip.id);
        if (trip.allowsParcels || myParcels.length) append(aside, parcelPanel(trip, parcels.items));
    }
    append(aside, section('details.driver', personRow(trip.driver, h('span', { class: 'sg-muted details-person__sub', i18n: 'details.contactsAfter' }))));
    return [main, aside];
}

function cargoInfo(cargo) {
    return h('dl', { class: 'details-info' },
        infoRow('fields.pickup', h('span', { text: cargo.from.label })),
        infoRow('fields.dropoff', h('span', { text: cargo.to.label })),
        infoRow('details.departure', dateTimeEl(cargo.departureAt)),
        infoRow('details.requiredVehicle', h('span', { i18n: `vehicleType.${cargo.vehicleType}` })),
        infoRow('fields.cargoType', h('span', { text: cargo.cargoType })),
        infoRow('fields.weightKg', h('span', { i18n: 'card.weight', i18nParams: { weight: formatNumber(cargo.weightKg, 3) } })),
        infoRow('fields.dimensions', h('span', { text: cargo.dimensions })),
        infoRow('fields.loaders', h('span', { i18n: `loaders.${cargo.loaders ?? 0}` })),
        infoRow('fields.budget', moneyEl(cargo.budget)));
}
function offerCard(offer, cargo, { asClient }) {
    const vehicle = offer.vehicle;
    const actions = h('div', { class: 'details-item__actions' });
    if (asClient && offer.status === 'PENDING' && cargo.acceptingOffers) {
        append(actions, actionButton('details.offers.accept', 'primary', () => services.acceptOffer(offer.id),
            { confirmKey: 'details.offers.acceptConfirm', successKey: 'details.offers.accepted' }));
    }
    if (offer.status === 'ACCEPTED' && ['DRIVER_SELECTED', 'COMPLETED'].includes(cargo.status)) append(actions, contactsButton(() => services.offerContacts(offer.id)));
    if (offer.status === 'ACCEPTED' && cargo.status === 'COMPLETED') append(actions, reviewWidget('cargo', cargo.id, offer, asClient ? offer.driver : cargo.client));
    const below = Number(offer.price) <= Number(cargo.budget);
    return h('li', { class: `details-item details-offer${offer.status === 'ACCEPTED' ? ' is-selected' : ''}` },
        h('div', { class: 'details-item__head' },
            asClient ? personRow(offer.driver, h('span', { class: 'sg-muted details-person__sub' },
                    `${vehicle.brand} ${vehicle.model} · `, h('span', { i18n: `vehicleType.${vehicle.type}` }),
                    vehicle.bodyType ? h('span', {}, ' · ', h('span', { i18n: `bodyType.${vehicle.bodyType}` })) : null,
                    vehicle.loadCapacityKg ? h('span', { i18n: 'details.offers.load', i18nParams: { weight: formatNumber(vehicle.loadCapacityKg, 3) } }) : null))
                : h('span', { class: 'sg-muted', i18n: 'details.offers.yourOffer' }),
            h('div', { class: 'details-offer__price' }, moneyEl(offer.price, 'strong'), statusBadge('offer', offer.status))),
        offer.comment ? h('p', { class: 'details-item__text', text: offer.comment }) : null,
        asClient && below && offer.status === 'PENDING' ? h('span', { class: 'sg-chip details-offer__tag', i18n: 'details.offers.withinBudget' }) : null,
        actions.childElementCount ? actions : null);
}

function clientOffersPanel(cargo, offers) {
    const panel = section(null, h('h2', { class: 'details-panel__title', i18n: 'details.offers.title', i18nParams: { count: offers.length } }));
    if (!offers.length) {
        append(panel, hint(cargo.acceptingOffers ? 'details.offers.empty' : 'details.offers.emptyClosed'));
        return panel;
    }
    const sorted = [...offers].sort((a, b) => Number(a.price) - Number(b.price) || String(a.id).localeCompare(String(b.id)));
    append(panel, h('ul', { class: 'details-list' }, sorted.map(offer => offerCard(offer, cargo, { asClient: true }))));
    return panel;
}

function manageCargoPanel(cargo) {
    const panel = section('details.manage.title',
        h('div', { class: 'details-status' }, statusBadge('cargo', cargo.status), hint(`details.cargoStatus.client.${cargo.status}`)));
    if (cargo.status === 'OPEN' && !cargo.acceptingOffers) append(panel, closedHint(false, cargo.status));
    if (['OPEN', 'DRIVER_SELECTED'].includes(cargo.status)) {
        append(panel, actionButton(cargo.status === 'OPEN' ? 'details.cargo.cancelRequest' : 'details.cargo.cancelTransport', 'danger',
            () => services.cancelCargo(cargo.id),
            { confirmKey: 'details.cargo.cancelConfirm', successKey: 'details.cargo.cancelled', block: true }));
    }
    return panel;
}

function driverOfferPanel(cargo, offers) {
    const mine = offers.filter(item => item.cargoRequestId === cargo.id);
    const active = mine.find(item => ACTIVE_OFFER.includes(item.status));
    const panel = section('details.offers.driverTitle',
        h('p', { class: 'details-price' }, h('span', { class: 'sg-muted', i18n: 'card.budget' }), ' ', moneyEl(cargo.budget, 'strong')));
    if (active) {
        append(panel, h('ul', { class: 'details-list' }, offerCard(active, cargo, { asClient: false })),
            hint(`details.offers.status.${active.status}`));
        if (active.status === 'PENDING') {
            append(panel, actionButton('details.offers.withdraw', 'danger', () => services.withdrawOffer(active.id),
                { confirmKey: 'details.offers.withdrawConfirm', successKey: 'details.offers.withdrawn', block: true }));
        }
        if (active.status === 'ACCEPTED' && cargo.status === 'DRIVER_SELECTED') {
            append(panel, h('div', { class: 'details-panel__actions' },
                actionButton('details.cargo.complete', 'dark', () => services.completeCargo(cargo.id),
                    { confirmKey: 'details.cargo.completeConfirm', successKey: 'details.cargo.completed', block: true }),
                actionButton('details.cargo.cancelTransport', 'danger', () => services.cancelCargo(cargo.id),
                    { confirmKey: 'details.cargo.cancelConfirm', successKey: 'details.cargo.cancelled', block: true })));
        }
        if (active.status === 'ACCEPTED' && cargo.status !== 'DRIVER_SELECTED') append(panel, hint(`details.cargoStatus.driver.${cargo.status}`));
        return panel;
    }
    const last = mine[0];
    if (last) append(panel, h('div', { class: 'details-status' }, statusBadge('offer', last.status), hint(`details.offers.status.${last.status}`)));
    if (!cargo.acceptingOffers) {
        append(panel, closedHint(false, cargo.status === 'OPEN' ? 'OPEN' : cargo.status));
        return panel;
    }
    if (!account.vehicle) {
        const next = encodeURIComponent(`/details.html?type=cargo&id=${cargo.id}`);
        append(panel, hint('details.offers.needVehicle'),
            h('a', { class: 'sg-btn sg-btn--primary sg-btn--block', href: `/auth.html?mode=vehicle&next=${next}`, i18n: 'nav.addVehicle' }));
        return panel;
    }
    if (account.vehicle.type !== cargo.vehicleType) {
        append(panel, hint('details.offers.typeMismatch', null, 'is-warning'));
        return panel;
    }
    const form = h('form', { class: 'sg-form', novalidate: true },
        h('div', { class: 'sg-field' },
            h('label', { class: 'sg-label', for: 'offer-price', i18n: 'details.offers.priceLabel' }),
            h('input', { class: 'sg-input', id: 'offer-price', name: 'price', type: 'number', inputmode: 'decimal', min: '0', step: '0.01', 'data-keep': 'offer-price', 'data-i18n-placeholder': 'details.offers.pricePlaceholder' })),
        h('div', { class: 'sg-field' },
            h('label', { class: 'sg-label', for: 'offer-comment' }, h('span', { i18n: 'fields.comment' }), ' ', h('span', { class: 'sg-label__optional', i18n: 'fields.optional' })),
            h('textarea', { class: 'sg-textarea', id: 'offer-comment', name: 'comment', maxlength: '1000', 'data-keep': 'offer-comment', 'data-i18n-placeholder': 'details.offers.commentPlaceholder' })),
        h('button', { type: 'submit', class: 'sg-btn sg-btn--primary sg-btn--block' }, h('span', { i18n: 'details.offers.send' })));
    form.addEventListener('submit', event => submitInline(event, form, () => {
        const price = form.elements.price.value.trim();
        if (!price) return { errors: { price: 'required' } };
        if (!moneyValid(price)) return { errors: { price: 'invalid_money' } };
        const comment = form.elements.comment.value.trim() || null;
        return { action: withPhone(() => services.sendOffer(cargo.id, { price, comment })), successKey: 'details.offers.sent' };
    }));
    append(panel, form);
    return panel;
}

async function renderCargo(cargo) {
    const isAuthor = account && cargo.client.id === account.id;
    const main = h('div', { class: 'details-main' },
        h('article', { class: 'sg-card details-card' },
            h('div', { class: 'details-head' },
                h('div', { class: 'details-head__chips' },
                    h('span', { class: 'sg-chip sg-chip--dark', i18n: 'card.cargo' }),
                    statusBadge('cargo', cargo.status),
                    isAuthor ? h('span', { class: 'sg-chip', i18n: 'details.yours' }) : null),
                h('h1', { class: 'details-head__title', text: cargo.cargoType }),
                routeTitle(cargo.from, cargo.to, 'p', 'sg-route details-head__subroute'),
                h('p', { class: 'details-head__meta sg-muted' }, icon('calendar', 0.85), dateTimeEl(cargo.departureAt))),
            mapBlock(cargo.from, cargo.to),
            cargoInfo(cargo)),
        cargo.comment ? section('details.clientComment', h('p', { class: 'details-comment', text: cargo.comment })) : null);
    const aside = h('aside', { class: 'details-aside' });
    if (isAuthor) {
        const offers = await loadAllPages(params => services.cargoOffers(cargo.id, params));
        append(aside, manageCargoPanel(cargo));
        append(main, clientOffersPanel(cargo, offers.items));
    } else if (!account) {
        append(aside, guestPanel('details.guest.cargo'));
    } else {
        const offers = await loadAllPages(services.myCargoOffers);
        append(aside, driverOfferPanel(cargo, offers.items));
    }
    append(aside, section('details.client', personRow(cargo.client, h('span', { class: 'sg-muted details-person__sub', i18n: 'details.contactsAfter' }))));
    return [main, aside];
}






async function renderParcelOrder(order) {
    const isAuthor = account?.id === order.sender.id;
    const main = h('div', { class: 'details-main' },
        h('article', { class: 'sg-card details-card' },
            h('div', { class: 'details-head' },
                h('div', { class: 'details-head__chips' },
                    h('span', { class: 'sg-chip', i18n: 'card.parcelOrder' }),
                    statusBadge('parcelOrder', order.status),
                    isAuthor ? h('span', { class: 'sg-chip', i18n: 'details.yours' }) : null),
                routeTitle(order.from, order.to, 'h1', 'sg-route details-head__route'),
                h('p', { class: 'details-head__meta sg-muted' }, icon('calendar', 0.85), dateTimeEl(`${order.date}T12:00:00+06:00`, 'date'))),
            mapBlock(order.from, order.to),
            h('dl', { class: 'details-info' },
                infoRow('search.from', h('span', { text: order.from.label })),
                infoRow('search.to', h('span', { text: order.to.label })),
                infoRow('fields.parcelCategory', h('span', { i18n: `parcelCategory.${order.category}` })),
                infoRow('fields.weightKg', h('span', { dataset: { number: order.weightKg }, text: formatNumber(order.weightKg, 3) })),
                infoRow('fields.parcelDimensions', h('span', { text: order.dimensions || '—' })),
                infoRow('fields.budget', moneyEl(order.budget)))),
        section('fields.parcelDescription', h('p', { class: 'details-comment', text: order.description })));

    const sender = section('details.parcelOrder.sender', personRow(order.sender));
    if (isAuthor && account.phone) {
        append(sender, h('dl', { class: 'details-info' }, infoRow('fields.phone', h('span', { text: account.phone }))));
    }
    const offerPanels = await renderParcelOffers(order, account, () => reload());
    return [main, h('aside', { class: 'details-aside' }, sender, ...offerPanels)];
}

function rideInfo(ride) {
    return h('dl', { class: 'details-info' },
        infoRow('search.from', h('span', { text: ride.from.label })),
        infoRow('search.to', h('span', { text: ride.to.label })),
        infoRow('details.departure', dateTimeEl(ride.departureAt)),
        infoRow('fields.passengers', h('span', { text: String(ride.passengers) })),
        infoRow('fields.baggage', yesNo(ride.baggage)),
        infoRow('fields.desiredPrice', ride.desiredPrice ? moneyEl(ride.desiredPrice) : h('span', { i18n: 'card.priceNotSet' })),
        infoRow('fields.contactMethod', h('span', { i18n: `contactMethod.${ride.contactMethod}` })));
}


function rideOfferForm(ride) {
    const form = h('form', { class: 'sg-form', novalidate: true },
        h('div', { class: 'sg-field' },
            h('label', {
                class: 'sg-label',
                for: 'ride-offer-price',
                i18n: 'fields.price'
            }),
            h('input', {
                class: 'sg-input',
                id: 'ride-offer-price',
                name: 'price',
                type: 'number',
                inputmode: 'decimal',
                min: '0',
                step: '0.01',
                'data-keep': 'ride-offer-price'
            })),
        h('div', { class: 'sg-field' },
            h('label', {
                class: 'sg-label',
                for: 'ride-offer-comment',
                i18n: 'fields.comment'
            }),
            h('textarea', {
                class: 'sg-textarea',
                id: 'ride-offer-comment',
                name: 'comment',
                maxlength: '1000',
                'data-keep': 'ride-offer-comment'
            })),
        h('button', {
            type: 'submit',
            class: 'sg-btn sg-btn--primary sg-btn--block'
        }, h('span', { i18n: 'details.ride.sendOffer' }))
    );

    form.addEventListener('submit', event => submitInline(event, form, () => {
        const price = form.elements.price.value.trim();

        if (!price) {
            return { errors: { price: 'required' } };
        }

        if (!moneyValid(price)) {
            return { errors: { price: 'invalid_money' } };
        }

        const comment = form.elements.comment.value.trim() || null;

        return {
            action: withPhone(() => services.sendRideOffer(ride.id, {
                price,
                comment
            })),
            successKey: 'details.ride.offerSent'
        };
    }));

    return form;
}



function rideOfferCard(offer, ride, { asPassenger }) {
    const actions = h('div', { class: 'details-item__actions' });

    if (asPassenger && offer.status === 'PENDING' && ride.status === 'OPEN' && ride.active) {
        append(actions, actionButton(
            'details.ride.acceptOffer',
            'primary',
            () => services.acceptRideOffer(offer.id),
            {
                confirmKey: 'details.ride.acceptConfirm',
                successKey: 'details.ride.accepted'
            }
        ));
    }

    if (!asPassenger && offer.status === 'PENDING' && ride.status === 'OPEN' && ride.active) {
        append(actions, actionButton(
            'details.ride.withdrawOffer',
            'danger',
            () => services.withdrawRideOffer(offer.id),
            {
                confirmKey: 'details.ride.withdrawConfirm',
                successKey: 'details.ride.withdrawn'
            }
        ));
    }

    if (offer.status === 'ACCEPTED' && ride.status === 'DRIVER_SELECTED') {
        append(actions, contactsButton(() => services.rideRequestContacts(ride.id)));
    }

    const vehicle = offer.vehicle;

    return h('li', {
            class: `details-item details-offer${offer.status === 'ACCEPTED' ? ' is-selected' : ''}`
        },
        h('div', { class: 'details-item__head' },
            asPassenger
                ? personRow(offer.driver, h('span', {
                        class: 'sg-muted details-person__sub'
                    },
                    vehicle
                        ? `${vehicle.brand} ${vehicle.model} · `
                        : '',
                    vehicle
                        ? h('span', { i18n: `vehicleType.${vehicle.type}` })
                        : null
                ))
                : h('span', {
                    class: 'sg-muted details-person__sub',
                    i18n: 'details.ride.yourOffer'
                }),
            h('div', { class: 'details-offer__price' },
                moneyEl(offer.price, 'strong'),
                statusBadge('offer', offer.status)
            )
        ),
        offer.comment
            ? h('p', { class: 'details-item__text', text: offer.comment })
            : null,
        actions.childElementCount ? actions : null
    );
}

function passengerRideOffersPanel(ride, offers) {
    const panel = section(
        null,
        h('h2', {
            class: 'details-panel__title',
            i18n: 'details.ride.offersTitle',
            i18nParams: { count: offers.length }
        })
    );

    if (!offers.length) {
        append(panel, hint('details.ride.noOffers'));
        return panel;
    }

    const sorted = [...offers].sort(
        (a, b) => Number(a.price) - Number(b.price)
    );

    append(panel, h('ul', { class: 'details-list' },
        sorted.map(offer => rideOfferCard(offer, ride, { asPassenger: true }))
    ));

    return panel;
}

function driverRideOfferPanel(ride, offers) {
    const mine = offers.filter(offer => offer.rideRequestId === ride.id);
    const active = mine.find(offer => offer.status === 'PENDING' || offer.status === 'ACCEPTED');
    const panel = section('details.ride.driverOffersTitle');

    if (active) {
        append(panel,
            h('ul', { class: 'details-list' },
                rideOfferCard(active, ride, { asPassenger: false })
            )
        );

        if (active.status === 'ACCEPTED' && ride.status === 'DRIVER_SELECTED') {
            append(panel,
                actionButton(
                    'details.ride.complete',
                    'dark',
                    () => services.completeRideRequest(ride.id),
                    {
                        confirmKey: 'details.ride.completeConfirm',
                        successKey: 'details.ride.completed',
                        block: true
                    }
                ),
                actionButton(
                    'details.ride.cancel',
                    'danger',
                    () => services.cancelRideRequest(ride.id),
                    {
                        confirmKey: 'details.ride.cancelConfirm',
                        successKey: 'details.ride.cancelled',
                        block: true
                    }
                )
            );
        }

        return panel;
    }

    if (mine.length) {
        const last = mine[0];
        append(panel,
            h('div', { class: 'details-status' },
                statusBadge('offer', last.status)
            )
        );
    }

    if (ride.status !== 'OPEN' || !ride.active) {
        append(panel, hint('details.ride.offersClosed'));
        return panel;
    }

    if (!account.vehicle) {
        const next = encodeURIComponent(`/details.html?type=ride&id=${ride.id}`);
        append(panel,
            hint('details.offers.needVehicle'),
            h('a', {
                class: 'sg-btn sg-btn--primary sg-btn--block',
                href: `/auth.html?mode=vehicle&next=${next}`,
                i18n: 'nav.addVehicle'
            })
        );
        return panel;
    }

    append(panel, rideOfferForm(ride));
    return panel;
}



function rideStatePanel(ride, isAuthor) {
    const panel = section('details.ride.title',
        ride.desiredPrice
            ? h('p', { class: 'details-price' },
                moneyEl(ride.desiredPrice, 'strong'),
                h('span', {
                    class: 'sg-muted',
                    i18n: 'details.passenger.perSeat'
                }))
            : null,
        h('div', { class: 'details-status' },
            statusBadge('ride', ride.status),
            hint(
                ride.status === 'OPEN' && !ride.active
                    ? 'details.closedByTime'
                    : `details.ride.status.${ride.status}`,
                null,
                ride.status === 'OPEN' && !ride.active
                    ? 'is-warning'
                    : ''
            )));

    if (isAuthor && ['OPEN', 'DRIVER_SELECTED'].includes(ride.status)) {
        append(panel, actionButton(
            'details.ride.cancel',
            'danger',
            () => services.cancelRideRequest(ride.id),
            {
                confirmKey: 'details.ride.cancelConfirm',
                successKey: 'details.ride.cancelled',
                block: true
            }
        ));
    }

    return panel;
}


async function renderRide(ride) {
    const isAuthor = Boolean(account && ride.passenger.id === account.id);

    const main = h('div', { class: 'details-main' },
        h('article', { class: 'sg-card details-card' },
            h('div', { class: 'details-head' },
                h('div', { class: 'details-head__chips' },
                    h('span', { class: 'sg-chip sg-chip--dark', i18n: 'card.ride' }),
                    statusBadge('ride', ride.status),
                    isAuthor ? h('span', { class: 'sg-chip', i18n: 'details.yours' }) : null),
                routeTitle(ride.from, ride.to, 'h1', 'sg-route details-head__route'),
                h('p', { class: 'details-head__meta sg-muted' },
                    icon('calendar', 0.85),
                    dateTimeEl(ride.departureAt))),
            mapBlock(ride.from, ride.to),
            rideInfo(ride)),
        ride.comment
            ? section('details.passengerComment',
                h('p', { class: 'details-comment', text: ride.comment }))
            : null);

    const aside = h('aside', { class: 'details-aside' },
        rideStatePanel(ride, isAuthor));

    if (isAuthor) {
        const offers = await loadAllPages(
            params => services.rideOffers(ride.id, params)
        );

        append(main, passengerRideOffersPanel(ride, offers.items));
    } else if (!account) {
        append(aside, guestPanel('details.guest.ride'));
    } else {
        const offers = await loadAllPages(services.myRideOffers);

        append(aside, driverRideOfferPanel(ride, offers.items));
    }

    append(aside,
        section('details.passengerAuthor',
            personRow(ride.passenger,
                h('span', {
                    class: 'sg-muted details-person__sub',
                    i18n: 'details.ride.contactsHidden'
                }))));

    return [main, aside];
}


const LOADERS = {
    trip: () => services.getTrip(id),
    cargo: () => services.getCargo(id),
    parcel: () => services.getParcelOrder(id),
    ride: () => services.getRideRequest(id)
};

const RENDERERS = {
    trip: renderTrip,
    cargo: renderCargo,
    parcel: renderParcelOrder,
    ride: renderRide
};

const CRUMBS = {
    trip: 'details.crumbTrip',
    cargo: 'details.crumbCargo',
    parcel: 'details.crumbParcel',
    ride: 'details.crumbRide'
};


function keepValues() {
    const values = {};
    root.querySelectorAll('[data-keep]').forEach(control => {
        if (control.value) values[control.dataset.keep] = control.value;
    });
    return values;
}

function restoreValues(values) {
    root.querySelectorAll('[data-keep]').forEach(control => {
        if (values[control.dataset.keep] !== undefined) control.value = values[control.dataset.keep];
    });
}

async function reload({ initial = false } = {}) {
    const token = ++loadToken;
    const kept = keepValues();
    if (initial) renderState(root, 'loading');
    try {

        const publication = await LOADERS[type]();
        const [main, aside] = await RENDERERS[type](publication);

        if (token !== loadToken) return;
        const layout = h('div', { class: 'details-layout' }, main, aside);
        unmountRoute();
        root.replaceChildren(layout);
        mountRoute();
        root.removeAttribute('aria-busy');
        translate(root);
        restoreValues(kept);
        mountReviews(root);
        loadRatings(root);
    } catch (error) {
        if (token !== loadToken) return;
        if (!initial) {
            notifyError(error);
            return;
        }
        const notFound = error.status === 404;
        renderState(root, 'error', {
            titleKey: notFound ? 'details.notFoundTitle' : 'states.errorTitle',
            textKey: notFound ? 'details.notFoundText' : 'states.errorText',
            onRetry: notFound ? null : () => reload({ initial: true }),
            action: notFound ? h('a', { class: 'sg-btn sg-btn--primary', href: '/', i18n: 'details.backToFeed' }) : null
        });
    }
}

function showCreatedNotice() {
    if (query.get('created') !== '1') return;
    notice.replaceChildren(h('div', { class: 'sg-alert sg-alert--success details-notice', role: 'status' },
        icon('check'), h('span', { i18n: `details.created.${type}` })));
    translate(notice);
    const params = new URLSearchParams(window.location.search);
    params.delete('created');
    history.replaceState(null, '', `${window.location.pathname}?${params}`);
}

async function start() {
    account = await initPage({ active: 'home' });

    setText(document.getElementById('crumb-current'), CRUMBS[type]);

    if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(id)) {
        renderState(root, 'error', {
            titleKey: 'details.notFoundTitle', textKey: 'details.notFoundText',
            action: h('a', { class: 'sg-btn sg-btn--primary', href: '/', i18n: 'details.backToFeed' })
        });
        return;
    }
    document.addEventListener('sapargo:language', mountRoute);
    showCreatedNotice();
    await reload({ initial: true });
}

start();



