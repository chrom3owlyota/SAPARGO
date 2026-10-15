import { initPage, setAccount, loginHref } from './layout.js';
import { services } from './services.js';
import { setText, translate } from './i18n.js';
import {
    h, runBusy, clearFieldErrors, showFieldError, handleFormError, showFormAlert, notify,
    normalizePhone, isValidPhone, formatNumber, append
} from './ui.js';
import { vehicleFields, fillVehicle, readVehicle, validateVehicle } from './vehicle-form.js';

const nameForm = document.getElementById('name-form');
const phoneForm = document.getElementById('phone-form');
const vehicleForm = document.getElementById('vehicle-form');
const vehicleView = document.getElementById('vehicle-view');
const vehicleEmpty = document.getElementById('vehicle-empty');

let account = null;
let vehicleMode = null;

function renderHeader() {
    document.getElementById('profile-avatar').textContent = (account.name || '?').trim().charAt(0).toUpperCase();
    document.getElementById('profile-name').textContent = account.name;
    document.getElementById('profile-email').textContent = account.email;
    setText(document.getElementById('profile-language'), `profile.languages.${account.language}`);
    document.getElementById('profile-public-link').href = `/user.html?id=${encodeURIComponent(account.id)}`;
    const roles = document.getElementById('profile-roles');
    roles.replaceChildren(...account.roles.map(role => h('span', { class: 'sg-chip', i18n: `profile.roles.${role}` })));
}

function infoRow(labelKey, value) {
    return h('div', { class: 'profile-info__row' }, h('dt', { i18n: labelKey }), h('dd', {}, value));
}

function renderVehicle() {
    const vehicle = account.vehicle;
    vehicleView.hidden = !vehicle || vehicleMode !== null;
    vehicleEmpty.hidden = Boolean(vehicle) || vehicleMode !== null;
    vehicleForm.hidden = vehicleMode === null;
    if (!vehicle) return;
    const info = document.getElementById('vehicle-info');
    info.replaceChildren();
    append(info,
        infoRow('vehicle.fields.type', h('span', { i18n: `vehicleType.${vehicle.type}` })),
        infoRow('vehicle.fields.brand', h('span', { text: `${vehicle.brand} ${vehicle.model}` })),
        infoRow('vehicle.fields.color', h('span', { text: vehicle.color })),
        infoRow('vehicle.fields.licensePlate', h('span', { text: vehicle.licensePlate })),
        infoRow('vehicle.fields.passengerCapacity', h('span', { text: String(vehicle.passengerCapacity) })),
        vehicle.loadCapacityKg ? infoRow('vehicle.fields.loadCapacityKg', h('span', { text: formatNumber(vehicle.loadCapacityKg, 3) })) : null,
        vehicle.bodyType ? infoRow('vehicle.fields.bodyType', h('span', { i18n: `bodyType.${vehicle.bodyType}` })) : null);
    translate(info);
}

function openVehicleForm(mode) {
    vehicleMode = mode;
    clearFieldErrors(vehicleForm);
    vehicleForm.reset();
    setText(document.getElementById('vehicle-form-hint'), mode === 'edit' ? 'profile.editVehicleHint' : 'profile.addVehicleHint');
    if (mode === 'edit') fillVehicle(vehicleForm, '', account.vehicle);
    else fillVehicle(vehicleForm, '', { type: '', brand: '', model: '', licensePlate: '', color: '', passengerCapacity: '', loadCapacityKg: null, bodyType: '' });
    renderVehicle();
    vehicleForm.querySelector('select, input')?.focus();
}

function closeVehicleForm() {
    vehicleMode = null;
    clearFieldErrors(vehicleForm);
    renderVehicle();
}

function updateAccount(next) {
    account = next;
    setAccount(account);
    renderHeader();
}

async function submitName(event) {
    event.preventDefault();
    const button = nameForm.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(nameForm);
    const name = nameForm.elements.name.value.trim();
    if (!name) {
        showFieldError(nameForm, 'name', 'required');
        nameForm.elements.name.focus();
        return;
    }
    await runBusy(button, async () => {
        try {
            updateAccount(await services.updateName(name));
            nameForm.elements.name.value = account.name;
            notify('profile.nameSaved');
        } catch (error) {
            handleFormError(nameForm, error);
        }
    });
}

async function submitPhone(event) {
    event.preventDefault();
    const button = phoneForm.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(phoneForm);
    const phone = normalizePhone(phoneForm.elements.phone.value);
    if (!phone) {
        showFieldError(phoneForm, 'phone', 'required');
        phoneForm.elements.phone.focus();
        return;
    }
    if (!isValidPhone(phone)) {
        showFieldError(phoneForm, 'phone', 'invalid_phone');
        phoneForm.elements.phone.focus();
        return;
    }
    await runBusy(button, async () => {
        try {
            updateAccount(await services.updatePhone(phone));
            phoneForm.elements.phone.value = account.phone;
            notify('profile.phoneSaved');
        } catch (error) {
            handleFormError(phoneForm, error);
        }
    });
}

async function submitVehicle(event) {
    event.preventDefault();
    const button = vehicleForm.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(vehicleForm);
    const vehicle = readVehicle(vehicleForm, '');
    if (!validateVehicle(vehicleForm, vehicle, '')) {
        vehicleForm.querySelector('[aria-invalid="true"]')?.focus();
        return;
    }
    if (vehicleMode === 'add' && !account.phone) {
        showFormAlert(vehicleForm, 'profile.phoneFirst');
        return;
    }
    await runBusy(button, async () => {
        try {
            if (vehicleMode === 'edit') await services.updateVehicle(vehicle);
            else await services.addVehicle(vehicle);
            const added = vehicleMode === 'add';
            updateAccount(await services.getAccount());
            vehicleMode = null;
            renderVehicle();
            notify(added ? 'profile.vehicleAdded' : 'vehicle.saved');
        } catch (error) {
            if (error.code === 'vehicle_in_use') {
                showFormAlert(vehicleForm, 'errors.vehicle_in_use');
                return;
            }
            handleFormError(vehicleForm, error);
        }
    });
}

function bind() {
    document.getElementById('vehicle-fields-slot').replaceWith(vehicleFields('', 'profile-vehicle'));
    translate(vehicleForm);
    nameForm.addEventListener('submit', submitName);
    phoneForm.addEventListener('submit', submitPhone);
    vehicleForm.addEventListener('submit', submitVehicle);
    document.getElementById('vehicle-edit').addEventListener('click', () => openVehicleForm('edit'));
    document.getElementById('vehicle-add').addEventListener('click', () => openVehicleForm('add'));
    document.getElementById('vehicle-cancel').addEventListener('click', closeVehicleForm);
}

async function start() {
    account = await initPage({ active: 'profile' });
    if (!account) {
        window.location.replace(loginHref());
        return;
    }
    bind();
    renderHeader();
    nameForm.elements.name.value = account.name;
    phoneForm.elements.phone.value = account.phone || '';
    renderVehicle();
    if (window.location.hash === '#vehicle' && !account.vehicle) {
        openVehicleForm('add');
        document.getElementById('vehicle').scrollIntoView({ block: 'start' });
    }
}

start();
