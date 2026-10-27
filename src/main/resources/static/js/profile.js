import { initPage, setAccount, loginHref } from './layout.js';
import { services } from './services.js';
import { setText, translate, t } from './i18n.js';
import { setRole } from './role-mode.js';
import { createPhotoPicker } from './photo-picker.js';
import {
    h, icon, runBusy, clearFieldErrors, showFieldError, handleFormError, showFormAlert, notify, notifyError,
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
    const profileUrl = `/user.html?id=${encodeURIComponent(account.id)}`;
    document.getElementById('profile-public-link').href = profileUrl;
    document.getElementById('profile-rating').href = `${profileUrl}#reviews`;
    document.getElementById('profile-reviews-link').href = `${profileUrl}#reviews`;
    document.getElementById('profile-admin-link').hidden = !account.roles.includes('ADMIN');
}

async function loadRating() {
    const link = document.getElementById('profile-rating');
    try {
        const profile = await services.getPublicProfile(account.id);
        if (profile.rating === null || profile.rating === undefined) setText(link, 'profileUi.noReviews');
        else setText(link, 'reviews.summary', { average: formatNumber(profile.rating, 1), count: profile.reviewsCount });
    } catch {
        setText(link, 'publicProfile.reviewsTitle');
    }
}

function infoRow(labelKey, value) {
    return h('div', { class: 'profile-info__row' }, h('dt', { i18n: labelKey }), h('dd', {}, value));
}

function renderVehicle() {
    const vehicle = account.vehicle;
    vehicleView.hidden = !vehicle || vehicleMode !== null;
    vehicleEmpty.hidden = Boolean(vehicle) || vehicleMode !== null;
    vehicleForm.hidden = vehicleMode === null;
    document.getElementById('vehicle-phone-field').hidden = Boolean(account.phone) || vehicleMode !== 'add';
    vehicleForm.elements.phone.required = !account.phone && vehicleMode === 'add';
    if (!vehicle) return;
    document.getElementById('vehicle-name').textContent = `${vehicle.brand} ${vehicle.model}`;
    const info = document.getElementById('vehicle-info');
    info.replaceChildren();
    append(info,
        infoRow('vehicle.fields.type', h('span', { i18n: `vehicleType.${vehicle.type}` })),
        infoRow('vehicle.fields.color', h('span', { text: vehicle.color })),
        infoRow('vehicle.fields.licensePlate', h('span', { text: vehicle.licensePlate })),
        infoRow('vehicle.fields.passengerCapacity', h('span', { text: String(vehicle.passengerCapacity) })),
        vehicle.loadCapacityKg ? infoRow('vehicle.fields.loadCapacityKg', h('span', { text: formatNumber(vehicle.loadCapacityKg, 3) })) : null,
        vehicle.bodyType ? infoRow('vehicle.fields.bodyType', h('span', { i18n: `bodyType.${vehicle.bodyType}` })) : null);
    translate(info);
}

function openVehicleForm(mode) {
    vehicleMode = mode;
    document.getElementById('driver-ready').hidden = true;
    clearFieldErrors(vehicleForm);
    vehicleForm.reset();
    setText(document.getElementById('vehicle-form-hint'), mode === 'edit' ? 'profile.editVehicleHint' : 'profileUi.addVehicleHint');
    fillVehicle(vehicleForm, '', mode === 'edit' ? account.vehicle : {
        type: '', brand: '', model: '', licensePlate: '', color: '', passengerCapacity: '', loadCapacityKg: null, bodyType: ''
    });
    renderVehicle();
    vehicleForm.querySelector('.sg-field:not([hidden]) input, .sg-field:not([hidden]) select')?.focus({ preventScroll: true });
}

function closeVehicleForm() {
    vehicleMode = null;
    clearFieldErrors(vehicleForm);
    renderVehicle();
    document.getElementById(account.vehicle ? 'vehicle-edit' : 'vehicle-add').focus({ preventScroll: true });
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
    if (!name || name.length > 100) {
        showFieldError(nameForm, 'name', name ? 'too_long' : 'required');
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

function validatePhone(form, phone) {
    if (!phone || !isValidPhone(phone)) {
        showFieldError(form, 'phone', phone ? 'invalid_phone' : 'required');
        return false;
    }
    return true;
}

async function submitPhone(event) {
    event.preventDefault();
    const button = phoneForm.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(phoneForm);
    const phone = normalizePhone(phoneForm.elements.phone.value);
    if (!validatePhone(phoneForm, phone)) {
        phoneForm.elements.phone.focus();
        return;
    }
    await runBusy(button, async () => {
        try {
            updateAccount(await services.updatePhone(phone));
            phoneForm.elements.phone.value = account.phone;
            renderVehicle();
            notify('profile.phoneSaved');
        } catch (error) {
            handleFormError(phoneForm, error);
        }
    });
}

function nextAfterVehicle() {
    const next = new URLSearchParams(window.location.search).get('next');
    if (!next) return null;
    try {
        const url = new URL(next, window.location.origin);
        if (url.origin !== window.location.origin || ['/auth.html', '/login.html', '/register.html', '/profile.html'].includes(url.pathname)) return null;
        return `${url.pathname}${url.search}${url.hash}`;
    } catch {
        return null;
    }
}

function showDriverReady() {
    const section = document.getElementById('driver-ready');
    const link = document.getElementById('driver-continue');
    const next = nextAfterVehicle();
    link.href = next || '/';
    setText(link, next ? 'authUi.continue' : 'profileUi.openDriver');
    section.hidden = false;
    link.focus({ preventScroll: true });
}

async function submitVehicle(event) {
    event.preventDefault();
    const button = vehicleForm.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(vehicleForm);
    const vehicle = readVehicle(vehicleForm, '');
    const needsPhone = vehicleMode === 'add' && !account.phone;
    const phone = normalizePhone(vehicleForm.elements.phone.value);
    let valid = validateVehicle(vehicleForm, vehicle, '');
    if (needsPhone && !validatePhone(vehicleForm, phone)) valid = false;
    if (!valid) {
        vehicleForm.querySelector('[aria-invalid="true"]')?.focus();
        return;
    }
    await runBusy(button, async () => {
        try {
            if (needsPhone) {
                updateAccount(await services.updatePhone(phone));
                phoneForm.elements.phone.value = account.phone;
                renderVehicle();
            }
            const added = vehicleMode === 'add';
            const savedVehicle = added ? await services.addVehicle(vehicle) : await services.updateVehicle(vehicle);
            updateAccount({
                ...account,
                vehicle: savedVehicle,
                roles: added ? [...new Set([...account.roles, 'DRIVER'])] : account.roles
            });
            vehicleMode = null;
            renderVehicle();
            if (added) showDriverReady();
            notify(added ? 'profile.vehicleAdded' : 'vehicle.saved');
        } catch (error) {
            if (error.code === 'vehicle_in_use') showFormAlert(vehicleForm, 'errors.vehicle_in_use');
            else handleFormError(vehicleForm, error);
        }
    });
}

function openHashSection() {
    if (window.location.hash === '#vehicle' && !account.vehicle) openVehicleForm('add');
    const target = document.getElementById(window.location.hash.slice(1));
    if (target?.tagName === 'DETAILS') target.open = true;
    if (target) requestAnimationFrame(() => target.scrollIntoView({ block: 'start' }));
}

function mountPhotoPreview(id, labelKey, maxFiles) {
    const picker = createPhotoPicker({ maxFiles });
    const content = h('details', { class: 'profile-photo-preview' },
        h('summary', { i18n: labelKey }),
        h('div', { class: 'profile-photo-preview__body' },
            h('p', { class: 'sg-hint', i18n: 'future.photos.previewOnly' }), picker.element));
    document.getElementById(id).replaceChildren(content);
    translate(content);
    window.addEventListener('pagehide', event => {
        if (!event.persisted) picker.destroy();
    });
}

function bind() {
    document.querySelectorAll('[data-profile-icon]').forEach(slot => slot.replaceChildren(icon(slot.dataset.profileIcon)));
    document.getElementById('vehicle-fields-slot').replaceWith(vehicleFields('', 'profile-vehicle'));
    translate(vehicleForm);
    mountPhotoPreview('profile-photo-slot', 'profileUi.profilePhoto', 1);
    mountPhotoPreview('vehicle-photo-slot', 'profileUi.vehiclePhotos', 6);
    nameForm.addEventListener('submit', submitName);
    phoneForm.addEventListener('submit', submitPhone);
    vehicleForm.addEventListener('submit', submitVehicle);
    document.getElementById('vehicle-edit').addEventListener('click', () => openVehicleForm('edit'));
    document.getElementById('vehicle-add').addEventListener('click', () => openVehicleForm('add'));
    document.getElementById('vehicle-cancel').addEventListener('click', closeVehicleForm);
    document.getElementById('driver-continue').addEventListener('click', () => setRole('driver', account));
    document.getElementById('driver-stay').addEventListener('click', () => { document.getElementById('driver-ready').hidden = true; });
    document.getElementById('profile-logout').addEventListener('click', event => runBusy(event.currentTarget, async () => {
        try {
            await services.logout();
            window.location.href = '/';
        } catch (error) {
            notifyError(error);
        }
    }));
    window.addEventListener('hashchange', openHashSection);
    document.addEventListener('sapargo:language', () => { document.title = `${t('nav.profile')} · SaparGo`; });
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
    openHashSection();
    document.title = `${t('nav.profile')} · SaparGo`;
    void loadRating();
}

start();
