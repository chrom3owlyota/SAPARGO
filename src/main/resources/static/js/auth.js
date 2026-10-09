import { initPage, setAccount } from './layout.js';
import { services, isDemo } from './services.js';
import { translate, setText, getLanguage } from './i18n.js';
import {
    h, runBusy, clearFieldErrors, showFieldError, handleFormError, showFormAlert, notify, notifyError,
    normalizePhone, isValidPhone, readQuery
} from './ui.js';
import { demoAccounts, DEMO_PASSWORD } from './demo/demo-api.js';

const CARGO_TYPES = ['PORTER', 'GAZELLE', 'TRUCK'];
const MODES = ['login', 'register', 'vehicle'];

const query = readQuery();
let mode = MODES.includes(query.get('mode')) ? query.get('mode') : 'login';
let account = null;

const loginForm = document.getElementById('login-form');
const registerForm = document.getElementById('register-form');
const vehicleForm = document.getElementById('vehicle-form');

function safeNext(fallback = '/') {
    const next = query.get('next');
    if (!next) return fallback;
    let url;
    try {
        url = new URL(next, window.location.origin);
    } catch {
        return fallback;
    }
    if (url.origin !== window.location.origin) return fallback;
    const path = `${url.pathname}${url.search}${url.hash}`;
    if (url.pathname === '/auth.html' && path !== '/auth.html?mode=vehicle') return fallback;
    return path;
}

function mountVehicleFields() {
    const template = document.getElementById('vehicle-fields');
    document.querySelectorAll('[data-vehicle-slot]').forEach(slot => {
        const prefix = slot.dataset.vehicleSlot;
        const idPrefix = prefix ? 'register-vehicle' : 'vehicle';
        const fragment = template.content.cloneNode(true);
        fragment.querySelectorAll('[data-name]').forEach(control => {
            control.name = `${prefix}${control.dataset.name}`;
            control.id = `${idPrefix}-${control.dataset.name}`;
        });
        fragment.querySelectorAll('[data-for]').forEach(label => {
            label.htmlFor = `${idPrefix}-${label.dataset.for}`;
        });
        slot.replaceWith(fragment);
    });
    document.querySelectorAll('[data-name="type"]').forEach(select => {
        select.addEventListener('change', () => toggleCargoFields(select.closest('form')));
    });
}

function toggleCargoFields(form) {
    const type = form.querySelector('[data-name="type"]').value;
    const cargo = CARGO_TYPES.includes(type);
    form.querySelectorAll('[data-cargo-only]').forEach(field => {
        field.hidden = !cargo;
        field.querySelectorAll('input, select').forEach(control => {
            control.required = cargo;
        });
    });
}

function readVehicle(form, prefix) {
    const value = name => form.elements[`${prefix}${name}`].value.trim();
    const type = value('type');
    const cargo = CARGO_TYPES.includes(type);
    return {
        type,
        brand: value('brand'),
        model: value('model'),
        color: value('color'),
        licensePlate: value('licensePlate').toUpperCase(),
        passengerCapacity: value('passengerCapacity') === '' ? '' : Number(value('passengerCapacity')),
        loadCapacityKg: cargo ? value('loadCapacityKg') : null,
        bodyType: cargo ? value('bodyType') : null
    };
}

function validateVehicle(form, vehicle, prefix) {
    let valid = true;
    const invalid = (name, code) => {
        showFieldError(form, `${prefix}${name}`, code);
        valid = false;
    };
    if (!vehicle.type) invalid('type', 'required');
    ['brand', 'model', 'licensePlate', 'color'].forEach(name => {
        if (!vehicle[name]) invalid(name, 'required');
    });
    if (vehicle.passengerCapacity === '') invalid('passengerCapacity', 'required');
    else if (!Number.isInteger(vehicle.passengerCapacity) || vehicle.passengerCapacity < 0 || vehicle.passengerCapacity > 60) {
        invalid('passengerCapacity', 'out_of_range');
    }
    if (CARGO_TYPES.includes(vehicle.type)) {
        if (!vehicle.loadCapacityKg) invalid('loadCapacityKg', 'required');
        else if (!(Number(vehicle.loadCapacityKg) > 0)) invalid('loadCapacityKg', 'out_of_range');
        if (!vehicle.bodyType) invalid('bodyType', 'required');
    }
    return valid;
}

function validatePassword(form, password, confirmation) {
    let valid = true;
    const bytes = new TextEncoder().encode(password).length;
    if (!password) {
        showFieldError(form, 'password', 'required');
        valid = false;
    } else if (password.length < 8 || password.length > 64 || bytes > 72) {
        showFieldError(form, 'password', 'invalid_length');
        valid = false;
    }
    if (!confirmation) {
        showFieldError(form, 'passwordConfirmation', 'required');
        valid = false;
    } else if (password && confirmation !== password) {
        showFieldError(form, 'passwordConfirmation', 'password_mismatch');
        valid = false;
    }
    return valid;
}

function isEmail(value) {
    return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
}

function focusFirstError(form) {
    form.querySelector('[aria-invalid="true"]')?.focus();
}

function isDriver() {
    return registerForm.elements.role.value === 'driver';
}

function applyRole() {
    const driver = isDriver();
    document.getElementById('register-vehicle').hidden = !driver;
    document.getElementById('register-phone-optional').hidden = driver;
    setText(document.getElementById('register-phone-hint'), driver ? 'auth.register.phoneHintDriver' : 'auth.register.phoneHintClient');
    setText(document.getElementById('role-hint'), `auth.register.roleHints.${driver ? 'driver' : 'client'}`);
    registerForm.elements.phone.required = driver;
    registerForm.querySelectorAll('#register-vehicle .sg-field.has-error').forEach(field => field.classList.remove('has-error'));
}

async function submitLogin(event) {
    event.preventDefault();
    const button = loginForm.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(loginForm);
    const email = loginForm.elements.email.value.trim().toLowerCase();
    const password = loginForm.elements.password.value;
    let valid = true;
    if (!email) {
        showFieldError(loginForm, 'email', 'required');
        valid = false;
    } else if (!isEmail(email)) {
        showFieldError(loginForm, 'email', 'invalid_email');
        valid = false;
    }
    if (!password) {
        showFieldError(loginForm, 'password', 'required');
        valid = false;
    }
    if (!valid) {
        focusFirstError(loginForm);
        return;
    }
    await runBusy(button, async () => {
        try {
            await services.login(email, password);
            notify('auth.login.success');
            window.location.href = safeNext();
        } catch (error) {
            if (error.code === 'invalid_credentials') {
                loginForm.elements.password.value = '';
                showFormAlert(loginForm, 'errors.invalid_credentials');
                loginForm.elements.password.focus();
                return;
            }
            handleFormError(loginForm, error);
        }
    });
}

async function submitRegister(event) {
    event.preventDefault();
    const button = registerForm.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(registerForm);
    const driver = isDriver();
    const elements = registerForm.elements;
    const body = {
        name: elements.name.value.trim(),
        email: elements.email.value.trim().toLowerCase(),
        password: elements.password.value,
        passwordConfirmation: elements.passwordConfirmation.value,
        language: getLanguage(),
        phone: normalizePhone(elements.phone.value) || null,
        vehicle: driver ? readVehicle(registerForm, 'vehicle.') : null
    };
    let valid = true;
    if (!body.name) {
        showFieldError(registerForm, 'name', 'required');
        valid = false;
    }
    if (!body.email) {
        showFieldError(registerForm, 'email', 'required');
        valid = false;
    } else if (!isEmail(body.email)) {
        showFieldError(registerForm, 'email', 'invalid_email');
        valid = false;
    }
    if (driver && !body.phone) {
        showFieldError(registerForm, 'phone', 'required');
        valid = false;
    } else if (body.phone && !isValidPhone(body.phone)) {
        showFieldError(registerForm, 'phone', 'invalid_phone');
        valid = false;
    }
    if (!validatePassword(registerForm, body.password, body.passwordConfirmation)) valid = false;
    if (driver && !validateVehicle(registerForm, body.vehicle, 'vehicle.')) valid = false;
    if (!valid) {
        focusFirstError(registerForm);
        return;
    }
    await runBusy(button, async () => {
        try {
            await services.register(body);
            notify('auth.register.success');
            window.location.href = safeNext(driver ? '/create.html?type=trip' : '/');
        } catch (error) {
            handleFormError(registerForm, error);
        }
    });
}

async function submitVehicle(event) {
    event.preventDefault();
    const button = vehicleForm.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(vehicleForm);
    const needsPhone = !account.phone;
    const phone = normalizePhone(vehicleForm.elements.phone.value);
    const vehicle = readVehicle(vehicleForm, '');
    let valid = validateVehicle(vehicleForm, vehicle, '');
    if (needsPhone && !phone) {
        showFieldError(vehicleForm, 'phone', 'required');
        valid = false;
    } else if (needsPhone && !isValidPhone(phone)) {
        showFieldError(vehicleForm, 'phone', 'invalid_phone');
        valid = false;
    }
    if (!valid) {
        focusFirstError(vehicleForm);
        return;
    }
    await runBusy(button, async () => {
        try {
            if (needsPhone) {
                account = await services.updatePhone(phone);
                setAccount(account);
                document.getElementById('vehicle-phone-field').hidden = true;
            }
            await services.addVehicle(vehicle);
            notify('vehicle.saved');
            window.location.href = safeNext('/create.html?type=trip');
        } catch (error) {
            handleFormError(vehicleForm, error);
        }
    });
}

function selectMode(next, { push = true } = {}) {
    mode = next;
    document.getElementById('auth-grid').dataset.mode = mode;
    document.querySelectorAll('[data-auth-tab]').forEach(tab => {
        const active = tab.dataset.authTab === mode;
        tab.setAttribute('aria-selected', String(active));
        tab.classList.toggle('is-active', active);
    });
    if (push) {
        const params = new URLSearchParams(window.location.search);
        params.set('mode', mode);
        history.replaceState(null, '', `${window.location.pathname}?${params}`);
    }
}

function showSignedIn() {
    document.getElementById('auth-tabs').hidden = true;
    document.getElementById('auth-grid').hidden = true;
    const signed = document.getElementById('signed-in');
    signed.hidden = false;
    setText(document.getElementById('signed-in-title'), 'auth.signedIn.title', { name: account.name });
    document.getElementById('signed-in-vehicle').hidden = Boolean(account.vehicle);
}

function showVehicleMode() {
    document.getElementById('auth-tabs').hidden = true;
    document.getElementById('auth-grid').hidden = true;
    setText(document.getElementById('auth-title'), 'vehicle.pageTitle');
    setText(document.getElementById('auth-lead'), 'vehicle.pageLead');
    document.getElementById('vehicle-card').hidden = false;
    if (account.vehicle) {
        vehicleForm.hidden = true;
        document.getElementById('vehicle-existing').hidden = false;
        const vehicle = account.vehicle;
        document.getElementById('vehicle-existing-name').textContent = `${vehicle.brand} ${vehicle.model}, ${vehicle.color} · ${vehicle.licensePlate}`;
        return;
    }
    document.getElementById('vehicle-phone-field').hidden = Boolean(account.phone);
    vehicleForm.elements.phone.required = !account.phone;
}

function renderDemoAccounts() {
    if (!isDemo || account) return;
    const section = document.getElementById('demo-accounts');
    section.hidden = false;
    setText(document.getElementById('demo-password'), 'demo.passwordNote', { password: DEMO_PASSWORD });
    const list = document.getElementById('demo-list');
    list.replaceChildren(...demoAccounts.map(item => {
        const button = h('button', { type: 'button', class: 'sg-btn sg-btn--outline sg-btn--sm' }, h('span', { i18n: 'demo.signInAs', i18nParams: { name: item.name } }));
        button.addEventListener('click', () => runBusy(button, async () => {
            try {
                await services.login(item.email, DEMO_PASSWORD);
                window.location.href = safeNext();
            } catch (error) {
                notifyError(error);
            }
        }));
        const roles = [h('span', { class: 'sg-chip', i18n: item.driver ? 'demo.roles.driver' : 'demo.roles.client' })];
        if (!item.phone) roles.push(h('span', { class: 'sg-chip', i18n: 'demo.roles.noPhone' }));
        return h('li', { class: 'auth-demo__item' },
            h('div', { class: 'auth-demo__info' }, h('strong', { text: item.name }), h('span', { class: 'sg-muted', text: item.email }), h('div', { class: 'auth-demo__roles' }, roles)),
            button);
    }));
    translate(section);
}

async function start() {
    account = await initPage({ active: 'auth' });
    mountVehicleFields();
    translate(document.querySelector('main'));
    loginForm.addEventListener('submit', submitLogin);
    registerForm.addEventListener('submit', submitRegister);
    vehicleForm.addEventListener('submit', submitVehicle);
    registerForm.querySelectorAll('[name="role"]').forEach(radio => radio.addEventListener('change', applyRole));
    document.querySelectorAll('[data-auth-tab]').forEach(tab => tab.addEventListener('click', () => selectMode(tab.dataset.authTab)));
    document.querySelectorAll('[data-auth-link]').forEach(link => link.addEventListener('click', event => {
        event.preventDefault();
        selectMode(link.dataset.authLink);
        document.getElementById(`${link.dataset.authLink}-card`).scrollIntoView({ behavior: 'smooth', block: 'start' });
    }));
    applyRole();

    if (mode === 'vehicle') {
        if (!account) {
            mode = 'login';
            showLoginNotice();
        } else {
            showVehicleMode();
            return;
        }
    }
    if (account) {
        showSignedIn();
        return;
    }
    selectMode(mode, { push: false });
    renderDemoAccounts();
}

function showLoginNotice() {
    document.querySelector('.auth__head').after(h('div', { class: 'sg-alert sg-alert--warning auth__notice', role: 'status' },
        h('span', { i18n: 'vehicle.loginFirst' })));
    if (!query.get('next')) query.set('next', '/auth.html?mode=vehicle');
}

start();
