import { initPage, setAccount, loginHref } from './layout.js';
import { services } from './services.js';
import { setText, translate } from './i18n.js';
import { getRole, setRole } from './role-mode.js';
import { appIcon } from './icons.js';
import { createPhotoPicker } from './photo-picker.js';
import {
    h, icon, avatar, runBusy, clearFieldErrors, showFieldError, handleFormError, renderState, notify,
    normalizePhone, isValidPhone, readQuery, bindStepper, formatDateTime, formatMoney, formatNumber, todayKey
} from './ui.js';
import { showSavedRoute } from './map.js';
import { bindPlaceInput, getPlace } from './place-input.js';
import { bindFreeTransportForm, collectFreeTransport, renderFreeTransportPreview, renderFreeTransportMap } from './free-transport.js';

const TYPES = ['trip', 'cargo', 'parcel', 'ride', 'free-transport'];
const forms = Object.fromEntries(
    TYPES.map(kind => [kind, document.getElementById(`${kind}-form`)])
);

const guard = document.getElementById('create-guard');
const layout = document.getElementById('create-layout');
const preview = document.getElementById('preview');

const requestedType = readQuery().get('type');
let type = TYPES.includes(requestedType) ? requestedType : null;
let account = null;
let seatsStepper = null;
const routeViews = new Map();

function renderMap(form) {
    const key = formType(form);
    const disclosure = form.querySelector('.create-map-disclosure');
    if (disclosure && !disclosure.open) return;
    if (key === 'free-transport') return renderFreeTransportMap(form);

    const container = document.getElementById(`${key}-map`);
    const from = getPlace(form.elements.from), to = getPlace(form.elements.to);
    const signature = JSON.stringify([from, to, document.documentElement.lang]);
    const previous = routeViews.get(key);
    if (previous?.signature === signature) return;
    previous?.destroy?.();
    container.className = 'create-map';
    if (!from || !to) {
        container.replaceChildren(h('p', { class: 'sg-muted', i18n: 'map.choosePoints' }));
        translate(container);
        routeViews.set(key, { signature });
        return;
    }
    routeViews.set(key, { signature, destroy: showSavedRoute(container, from, to) });
}

function formType(form) {
    return TYPES.find(key => forms[key] === form);
}

function departureAt(form) {
    const date = form.elements.date.value;
    const time = form.elements.time.value;
    return date && time ? `${date}T${time}:00+06:00` : '';
}

function isMoney(value) {
    return /^\d{1,10}(\.\d{1,2})?$/.test(value);
}

function availableTypes() {
    return getRole(account) === 'driver' ? ['trip', 'free-transport'] : ['ride', 'parcel', 'cargo'];
}

function renderChooser() {
    const choices = availableTypes();
    const icons = { trip: 'car', 'free-transport': 'truck', ride: 'car', parcel: 'package', cargo: 'truck' };
    const chooser = document.getElementById('create-chooser');
    chooser.replaceChildren(...choices.map(kind => {
        const button = h('button', { type: 'button', class: 'create-choice', on: { click: () => selectType(kind) } },
            h('span', { class: 'create-choice__icon' }, appIcon(icons[kind])),
            h('span', { class: 'create-choice__text' },
                h('strong', { i18n: `create.choose.${kind}` }),
                h('span', { i18n: `create.choose.${kind}Hint` })),
            appIcon('chevron-right'));
        return button;
    }));
    if (getRole(account) === 'client') {
        chooser.append(h('a', { class: 'create-choice', href: '/animals.html' },
            h('span', { class: 'create-choice__icon' }, appIcon('paw')),
            h('span', { class: 'create-choice__text' },
                h('strong', { i18n: 'create.choose.animals' }),
                h('span', { i18n: 'create.choose.animalsHint' })),
            appIcon('chevron-right')));
    }
    translate(chooser);
}

function selectType(next) {
    type = TYPES.includes(next) ? next : null;
    const choices = availableTypes();
    document.querySelectorAll('.create-switch [data-type]').forEach(tab => {
        const active = tab.dataset.type === type;
        tab.hidden = !choices.includes(tab.dataset.type);
        tab.setAttribute('aria-selected', String(active));
        tab.tabIndex = active ? 0 : -1;
        tab.classList.toggle('is-active', active);
    });
    document.querySelector('.create-switch').hidden = !type || !choices.includes(type);
    document.getElementById('create-chooser').hidden = Boolean(type);
    document.getElementById('create-back').hidden = !type;
    const params = new URLSearchParams(window.location.search);
    if (type) params.set('type', type);
    else params.delete('type');
    history.replaceState(null, '', `${window.location.pathname}${params.size ? `?${params}` : ''}`);
    setText(document.getElementById('create-title'), type ? `create.${type}.title` : 'create.choose.title');
    setText(document.getElementById('create-lead'), type ? `create.${type}.lead` : `create.choose.${getRole(account)}Lead`);
    if (type) setText(document.getElementById('preview-note'), `create.preview.${type}Note`);
    renderChooser();
    applyGuard();
}

function guardState(titleKey, textKey, action) {
    renderState(guard, 'empty', { icon: 'lock', titleKey, textKey, action });
}

function applyGuard() {
    guard.replaceChildren();

    Object.values(forms).forEach(form => {
        form.hidden = true;
    });

    layout.hidden = true;
    if (!type) return;
    if (!account) {
        guardState('create.guards.loginTitle', 'create.guards.loginText',
            h('a', { class: 'sg-btn sg-btn--primary', href: loginHref(), i18n: 'nav.login' }));
        return;
    }
    if (['trip', 'free-transport'].includes(type) && !account.vehicle) {
        const next = encodeURIComponent(`/create.html?type=${type}`);
        guardState('create.guards.vehicleTitle', 'create.guards.vehicleText',
            h('a', { class: 'sg-btn sg-btn--primary', href: `/profile.html?next=${next}#vehicle`, i18n: 'nav.addVehicle' }));
        return;
    }
    layout.hidden = false;
    forms[type].hidden = false;
    document.querySelectorAll('[data-phone-section]').forEach(section => {
        section.hidden = Boolean(account.phone);
    });
    renderPreview();
}

function renderVehicle() {
    const slot = document.getElementById('trip-vehicle');
    const vehicle = account?.vehicle;
    if (!vehicle) {
        slot.replaceChildren();
        return;
    }
    slot.replaceChildren(
        h('span', { class: 'create-vehicle__icon' }, appIcon('car')),
        h('div', {},
            h('strong', { text: `${vehicle.brand} ${vehicle.model}` }),
            h('p', { class: 'sg-muted' },
                h('span', { i18n: `vehicleType.${vehicle.type}` }),
                ` · ${vehicle.color} · ${vehicle.licensePlate}`)),
        h('p', { class: 'create-vehicle__note sg-hint', i18n: 'create.hints.vehicleFromAccount' }));
    const capacity = vehicle.passengerCapacity;
    const seats = document.getElementById('trip-seats');
    seats.max = String(capacity);
    if (Number(seats.value) > capacity) seats.value = String(capacity);
    if (capacity === 0) seats.value = '0';
    seatsStepper?.setMax(capacity);
    setText(document.getElementById('trip-seats-hint'), 'create.hints.seats', { count: capacity });
    translate(slot);
}

function syncPriceField() {
    const seats = Number(forms.trip.elements.offeredSeats.value);
    const field = document.getElementById('trip-price-field');
    const input = forms.trip.elements.pricePerPassenger;
    input.disabled = seats === 0;
    input.required = seats > 0;
    field.classList.toggle('is-disabled', seats === 0);
}

function syncTripExtras() {
    const form = forms.trip;
    const parcels = form.elements.allowsParcels.checked;
    const smallCargo = form.elements.allowsSmallCargo;
    smallCargo.disabled = !parcels;
    if (!parcels) smallCargo.checked = false;
    document.getElementById('trip-pickup-area-field').hidden = !form.elements.allowsPickupAtAddress.checked;
}

function updateCounter(textarea) {
    const counter = document.querySelector(`[data-counter-for="${textarea.id}"]`);
    if (counter) setText(counter, 'create.counter', { count: textarea.value.length, max: textarea.maxLength });
}

function previewRoute(form) {
    const from = getPlace(form.elements.from)?.label || form.elements.from.value.trim();
    const to = getPlace(form.elements.to)?.label || form.elements.to.value.trim();
    return h('h3', { class: 'sg-route' },
        from ? h('span', { text: from }) : h('span', { class: 'create-preview__empty', i18n: 'create.preview.from' }),
        icon('arrow-right'),
        to ? h('span', { text: to }) : h('span', { class: 'create-preview__empty', i18n: 'create.preview.to' }));
}

function previewDate(form) {
    const dateOnly = form === forms.parcel;
    const date = form.elements.date.value;
    const iso = dateOnly ? (date ? `${date}T12:00:00+06:00` : '') : departureAt(form);
    const format = dateOnly ? 'date' : 'datetime';
    return iso ? h('span', { dataset: { datetime: iso, format }, text: formatDateTime(iso, format) }) : h('span', { class: 'create-preview__empty', i18n: 'create.preview.noDate' });
}

function renderTripPreview() {
    const form = forms.trip;
    const seats = Number(form.elements.offeredSeats.value) || 0;
    const price = form.elements.pricePerPassenger.value;
    const vehicle = account?.vehicle;
    preview.replaceChildren(
        h('div', { class: 'create-preview__top' },
            h('span', { class: 'sg-chip', i18n: 'card.trip' }),
            form.elements.allowsParcels.checked ? h('span', { class: 'sg-muted', i18n: 'card.parcelsAllowed' }) : null),
        previewRoute(form),
        h('ul', { class: 'sg-meta' },
            h('li', {}, icon('calendar', 0.85), previewDate(form)),
            vehicle ? h('li', {}, icon('nut', 0.85), h('span', { text: `${vehicle.brand} ${vehicle.model}, ${vehicle.color}` })) : null,
            seats > 0
                ? h('li', {}, icon('users', 0.85), h('span', { i18n: 'card.seatsFree', i18nParams: { count: seats } }))
                : h('li', {}, icon('bag', 0.85), h('span', { i18n: 'card.parcelsOnly' }))),
        h('div', { class: 'create-preview__person' }, avatar(account.name), h('span', { text: account.name })),
        h('div', { class: 'create-preview__footer' },
            seats > 0 && isMoney(price)
                ? h('strong', { class: 'create-preview__price' }, h('span', { dataset: { money: price }, text: formatMoney(price) }), h('span', { i18n: 'card.perPassenger' }))
                : h('span', { class: 'sg-muted', i18n: seats > 0 ? 'create.preview.noPrice' : 'card.priceByAgreement' })));
}

function renderCargoPreview() {
    const form = forms.cargo;
    const vehicleType = form.elements.vehicleType.value;
    const cargoType = form.elements.cargoType.value.trim();
    const weight = form.elements.weightKg.value;
    const budget = form.elements.budget.value;
    preview.replaceChildren(
        h('div', { class: 'create-preview__top' },
            h('span', { class: 'sg-chip sg-chip--dark', i18n: 'card.cargo' }),
            vehicleType ? h('span', { class: 'sg-muted', i18n: `vehicleType.${vehicleType}` }) : null),
        cargoType ? h('h3', { class: 'create-preview__cargo', text: cargoType }) : h('h3', { class: 'create-preview__cargo create-preview__empty', i18n: 'create.preview.cargoType' }),
        previewRoute(form),
        h('ul', { class: 'sg-meta' },
            h('li', {}, icon('calendar', 0.85), previewDate(form)),
            Number(weight) > 0 ? h('li', {}, icon('database', 0.85), h('span', { i18n: 'card.weight', i18nParams: { weight: formatNumber(weight, 3) } })) : null),
        h('div', { class: 'create-preview__footer' },
            isMoney(budget)
                ? h('span', {}, h('span', { class: 'sg-muted', i18n: 'card.budget' }), ' ', h('strong', { dataset: { money: budget }, text: formatMoney(budget) }))
                : h('span', { class: 'sg-muted', i18n: 'create.preview.noBudget' })));
}


function renderParcelPreview() {
    const form = forms.parcel;
    const category = form.elements.category.value;
    const weight = form.elements.weightKg.value;
    const budget = form.elements.budget.value;
    preview.replaceChildren(
        h('span', { class: 'sg-chip', i18n: 'card.parcelOrder' }),
        previewRoute(form),
        h('ul', { class: 'sg-meta' },
            h('li', {}, icon('calendar', 0.85), previewDate(form)),
            category ? h('li', {}, icon('bag', 0.85), h('span', { i18n: `parcelCategory.${category}` })) : null,
            Number(weight) > 0 ? h('li', {}, icon('database', 0.85), h('span', { i18n: 'card.weight', i18nParams: { weight: formatNumber(weight, 3) } })) : null),
        h('div', { class: 'create-preview__footer' },
            isMoney(budget)
                ? h('span', {}, h('span', { class: 'sg-muted', i18n: 'card.budget' }), ' ', h('strong', { dataset: { money: budget }, text: formatMoney(budget) }))
                : h('span', { class: 'sg-muted', i18n: 'create.preview.noBudget' })));
}

function renderRidePreview() {
    const form = forms.ride;
    const passengers = Number(form.elements.passengers.value) || 1;
    const price = form.elements.desiredPrice.value.trim();
    const contact = form.elements.contactMethod.value;
    preview.replaceChildren(
        h('div', { class: 'create-preview__top' },
            h('span', { class: 'sg-chip', i18n: 'card.ride' }),
            contact ? h('span', { class: 'sg-muted', i18n: `contactMethod.${contact}` }) : null),
        previewRoute(form),
        h('ul', { class: 'sg-meta' },
            h('li', {}, icon('calendar', 0.85), previewDate(form)),
            h('li', {}, icon('users', 0.85), h('span', { i18n: 'card.passengers', i18nParams: { count: passengers } })),
            h('li', {}, icon('bag', 0.85), h('span', { i18n: form.elements.baggage.checked ? 'card.withBaggage' : 'card.noBaggage' }))),
        h('div', { class: 'create-preview__person' }, avatar(account.name), h('span', { text: account.name })),
        h('div', { class: 'create-preview__footer' },
            price && isMoney(price)
                ? h('strong', { class: 'create-preview__price' }, h('span', { dataset: { money: price }, text: formatMoney(price) }), h('span', { i18n: 'card.perPassenger' }))
                : h('span', { class: 'sg-muted', i18n: 'card.priceNotSet' })));
}


function renderPreview() {
    if (!account || layout.hidden) return;
    if (type === 'trip') renderTripPreview();
    else if (type === 'cargo') renderCargoPreview();
    else if (type === 'parcel') renderParcelPreview();
    else if (type === 'free-transport') renderFreeTransportPreview(preview, forms[type], account);
    else renderRidePreview();

    renderMap(forms[type]);
}

function validateCommon(form, invalid) {
    const from = getPlace(form.elements.from);
    const to = getPlace(form.elements.to);
    if (!form.elements.from.value.trim()) invalid('from', 'required');
    else if (!from) invalid('from', 'choose_place');
    if (!form.elements.to.value.trim()) invalid('to', 'required');
    else if (!to) invalid('to', 'choose_place');
    const dateOnly = form === forms.parcel;
    const iso = dateOnly ? '' : departureAt(form);
    if (!form.elements.date.value) invalid('date', 'required');
    else if (form.elements.date.value < todayKey()) invalid('date', dateOnly ? 'date_not_past' : 'must_be_future');
    if (!dateOnly) {
        if (!form.elements.time.value) invalid('time', 'required');
        else if (iso && new Date(iso).getTime() <= Date.now()) invalid('time', 'must_be_future');
    }
    if (!account.phone) {
        const phone = normalizePhone(form.elements.phone.value);
        if (!phone) invalid('phone', 'required');
        else if (!isValidPhone(phone)) invalid('phone', 'invalid_phone');
    }
    return { from, to, departureAt: iso };
}

function collectTrip() {
    const form = forms.trip;
    const errors = [];
    const invalid = (name, code) => errors.push([name, code]);
    const common = validateCommon(form, invalid);
    const seats = Number(form.elements.offeredSeats.value);
    const capacity = account.vehicle.passengerCapacity;
    const price = form.elements.pricePerPassenger.value.trim();
    if (!Number.isInteger(seats) || seats < 0 || seats > capacity) invalid('offeredSeats', 'out_of_range');
    if (seats > 0) {
        if (!price) invalid('pricePerPassenger', 'required');
        else if (!isMoney(price)) invalid('pricePerPassenger', 'invalid_money');
    }
    if (seats === 0 && !form.elements.allowsParcels.checked) invalid('offeredSeats', 'trip_needs_capability');
    const pickup = form.elements.allowsPickupAtAddress.checked;
    const pickupArea = form.elements.pickupArea.value.trim();
    const smallCargo = form.elements.allowsSmallCargo.checked;
    if (pickup && pickupArea.length > 200) invalid('pickupArea', 'too_long');
    if (smallCargo && !form.elements.allowsParcels.checked) invalid('allowsSmallCargo', 'requires_parcels');
    const body = {
        from: common.from, to: common.to, departureAt: common.departureAt, offeredSeats: seats,
        pricePerPassenger: seats > 0 ? price : null,
        allowsParcels: form.elements.allowsParcels.checked,
        allowsBaggage: form.elements.allowsBaggage.checked,
        allowsPickupAtAddress: pickup,
        pickupArea: pickup ? pickupArea || null : null,
        allowsSmallCargo: smallCargo,
        comment: form.elements.comment.value.trim() || null
    };
    return { errors, body };
}

function collectCargo() {
    const form = forms.cargo;
    const errors = [];
    const invalid = (name, code) => errors.push([name, code]);
    const common = validateCommon(form, invalid);
    const vehicleType = form.elements.vehicleType.value;
    const cargoType = form.elements.cargoType.value.trim();
    const weight = form.elements.weightKg.value.trim();
    const dimensions = form.elements.dimensions.value.trim();
    const budget = form.elements.budget.value.trim();
    if (!vehicleType) invalid('vehicleType', 'required');
    if (!cargoType) invalid('cargoType', 'required');
    if (!weight) invalid('weightKg', 'required');
    else if (!(Number(weight) > 0)) invalid('weightKg', 'out_of_range');
    if (!dimensions) invalid('dimensions', 'required');
    if (!budget) invalid('budget', 'required');
    else if (!isMoney(budget)) invalid('budget', 'invalid_money');
    const body = {
        from: common.from, to: common.to, departureAt: common.departureAt, vehicleType, cargoType,
        weightKg: weight, dimensions, budget, comment: form.elements.comment.value.trim() || null,
        loaders: Number(form.elements.loaders.value)
    };
    return { errors, body };
}


function collectParcel() {
    const form = forms.parcel;
    const errors = [];
    const invalid = (name, code) => errors.push([name, code]);
    const common = validateCommon(form, invalid);
    const category = form.elements.category.value;
    const description = form.elements.description.value.trim();
    const weightKg = form.elements.weightKg.value.trim();
    const dimensions = form.elements.dimensions.value.trim();
    const budget = form.elements.budget.value.trim();
    if (!category) invalid('category', 'required');
    if (!description) invalid('description', 'required');
    else if (description.length > 1000) invalid('description', 'too_long');
    if (!weightKg) invalid('weightKg', 'required');
    else if (!/^\d{1,9}(\.\d{1,3})?$/.test(weightKg) || Number(weightKg) <= 0) invalid('weightKg', 'parcel_weight');
    if (dimensions.length > 200) invalid('dimensions', 'too_long');
    if (!budget) invalid('budget', 'required');
    else if (!isMoney(budget)) invalid('budget', 'invalid_money');
    return {
        errors,
        body: {
            from: common.from,
            to: common.to,
            category,
            description,
            weightKg,
            dimensions: dimensions || null,
            date: form.elements.date.value,
            budget
        }
    };
}

function collectRide() {
    const form = forms.ride;
    const errors = [];
    const invalid = (name, code) => errors.push([name, code]);
    const common = validateCommon(form, invalid);
    const passengers = Number(form.elements.passengers.value);
    const price = form.elements.desiredPrice.value.trim();
    const contactMethod = form.elements.contactMethod.value;
    if (!Number.isInteger(passengers) || passengers < 1 || passengers > 8) invalid('passengers', 'out_of_range');
    if (price && !isMoney(price)) invalid('desiredPrice', 'invalid_money');
    if (!contactMethod) invalid('contactMethod', 'required');
    const body = {
        from: common.from,
        to: common.to,
        departureAt: common.departureAt,
        passengers,
        baggage: form.elements.baggage.checked,
        desiredPrice: price || null,
        comment: form.elements.comment.value.trim() || null,
        contactMethod: contactMethod || null
    };
    return { errors, body };
}

const COLLECTORS = {
    'free-transport': () => collectFreeTransport(forms['free-transport'], account),
    trip: collectTrip,
    cargo: collectCargo,
    parcel: collectParcel,
    ride: collectRide
};

const CREATORS = {
    'free-transport': body => services.createFreeTransport(body),
    trip: body => services.createTrip(body),
    cargo: body => services.createCargo(body),
    parcel: body => services.createParcelOrder(body),
    ride: body => services.createRideRequest(body)
};


async function ensurePhone(form) {
    if (account.phone) return;
    account = await services.updatePhone(normalizePhone(form.elements.phone.value));
    setAccount(account);
    form.querySelector('[data-phone-section]').hidden = true;
}

async function submit(event) {
    event.preventDefault();
    const form = event.currentTarget;

    const kind = formType(form);
    const button = form.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(form);
    const { errors, body } = COLLECTORS[kind]();

    if (errors.length) {
        errors.forEach(([name, code]) => showFieldError(form, name, code));
        const first = form.querySelector('[aria-invalid="true"]') || form.querySelector('.has-error input');
        first?.focus({ preventScroll: true });
        form.querySelector('.has-error')?.scrollIntoView({ block: 'center', behavior: 'smooth' });
        return;
    }
    await runBusy(button, async () => {
        try {
            await ensurePhone(form);
            const created = await CREATORS[kind](body);
            notify(`create.${kind}.success`);
            window.location.href = `/details.html?type=${kind}&id=${created.id}&created=1`;
        } catch (error) {
            if (error.code === 'phone_required') {
                account = { ...account, phone: null };
                form.querySelector('[data-phone-section]').hidden = false;
            }
            handleFormError(form, error);
        }
    });
}

function bindForms() {
    for (const form of Object.values(forms)) {
        bindPlaceInput(form.elements.from, { onChange: renderPreview });
        bindPlaceInput(form.elements.to, { onChange: renderPreview });
        if (formType(form) === 'free-transport') bindFreeTransportForm(form, renderPreview);
        else form.elements.date.min = todayKey();
        form.addEventListener('input', renderPreview);
        form.addEventListener('change', renderPreview);
        form.addEventListener('submit', submit);
        form.querySelectorAll('textarea[maxlength]').forEach(textarea => {
            textarea.addEventListener('input', () => updateCounter(textarea));
            updateCounter(textarea);
        });
    }
    seatsStepper = bindStepper(document.getElementById('trip-seats-stepper'));
    bindStepper(document.getElementById('ride-passengers-stepper'));
    forms.trip.elements.offeredSeats.addEventListener('input', syncPriceField);
    forms.trip.elements.allowsParcels.addEventListener('change', syncTripExtras);
    forms.trip.elements.allowsPickupAtAddress.addEventListener('change', syncTripExtras);
    document.querySelectorAll('.create-switch [data-type]').forEach(tab => {
        tab.addEventListener('click', () => {
            if (tab.dataset.type !== type) selectType(tab.dataset.type);
        });
        tab.addEventListener('keydown', event => {
            if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return;
            event.preventDefault();
            const tabs = [...document.querySelectorAll('.create-switch [data-type]')].filter(item => !item.hidden);
            const index = tabs.indexOf(tab);
            const target = event.key === 'Home' ? tabs[0] : event.key === 'End' ? tabs.at(-1)
                : tabs[(index + (event.key === 'ArrowRight' ? 1 : -1) + tabs.length) % tabs.length];
            selectType(target.dataset.type);
            target.focus();
        });
    });
    document.querySelectorAll('#create-back, [data-back-to-types]').forEach(button => {
        button.addEventListener('click', () => selectType(null));
    });
}

function prepareMaps() {
    for (const form of Object.values(forms)) {
        const map = form.querySelector('.create-map');
        if (!map) continue;
        const disclosure = h('details', { class: 'create-map-disclosure' },
            h('summary', {}, appIcon('map'), h('span', { i18n: 'create.choose.showMap' }), appIcon('chevron-right')));
        map.before(disclosure);
        disclosure.append(map);
        disclosure.addEventListener('toggle', () => {
            if (disclosure.open) renderMap(form);
        });
    }
}

function preparePhotos() {
    const pickers = [];
    for (const [kind, field] of [['cargo', 'dimensions'], ['parcel', 'description']]) {
        const picker = createPhotoPicker({ maxFiles: 6 });
        const disclosure = h('details', { class: 'create-photos' },
            h('summary', {}, h('span', { i18n: 'create.choose.photosPreview' }), appIcon('chevron-right')),
            h('div', { class: 'create-photos__body' },
                h('p', { class: 'sg-hint', i18n: 'future.photos.previewOnly' }), picker.element));
        forms[kind].elements[field].closest('.create-section').append(disclosure);
        pickers.push(picker);
    }
    window.addEventListener('pagehide', event => {
        if (!event.persisted) pickers.forEach(picker => picker.destroy());
    });
}

async function start() {
    account = await initPage({ active: 'create' });
    if (type && account?.vehicle) setRole(['trip', 'free-transport'].includes(type) ? 'driver' : 'client', account);
    prepareMaps();
    preparePhotos();
    bindForms();
    renderVehicle();
    syncPriceField();
    syncTripExtras();
    selectType(type);
    document.addEventListener('sapargo:language', renderPreview);
    document.addEventListener('sapargo:role', () => selectType(null));
    translate(document);
}

start();
