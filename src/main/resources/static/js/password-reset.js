import { initPage, setAccount } from './layout.js';
import { services } from './services.js';
import { translate, setText } from './i18n.js';
import { runBusy, clearFieldErrors, showFieldError, handleFormError, showFormAlert, renderState } from './ui.js';

const LINK_ERRORS = ['reset_link_invalid', 'reset_link_expired', 'reset_link_used'];
const VIEWS = ['reset-request', 'reset-sent', 'reset-checking', 'reset-form-card', 'reset-invalid', 'reset-done'];

const requestForm = document.getElementById('request-form');
const resetForm = document.getElementById('reset-form');
let token = '';
let account = null;

function show(view) {
    VIEWS.forEach(id => {
        document.getElementById(id).hidden = id !== view;
    });
}

function readToken() {
    const params = new URLSearchParams(window.location.hash.slice(1));
    return (params.get('token') || '').trim();
}

function forgetToken() {
    token = '';
    history.replaceState(null, '', window.location.pathname);
}

function isEmail(value) {
    return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
}

function showInvalid(code) {
    const reason = code === 'reset_link_expired' ? 'expired' : code === 'reset_link_used' ? 'used' : 'invalid';
    setText(document.getElementById('reset-invalid-text'), `passwordReset.invalid.${reason}`);
    show('reset-invalid');
}

function openRequest() {
    forgetToken();
    clearFieldErrors(requestForm);
    show('reset-request');
    requestForm.elements.email.focus();
}

async function submitRequest(event) {
    event.preventDefault();
    const button = requestForm.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(requestForm);
    const email = requestForm.elements.email.value.trim().toLowerCase();
    if (!email || !isEmail(email)) {
        showFieldError(requestForm, 'email', email ? 'invalid_email' : 'required');
        requestForm.elements.email.focus();
        return;
    }
    await runBusy(button, async () => {
        try {
            await services.requestPasswordReset(email);
            show('reset-sent');
        } catch (error) {
            if (error.code === 'too_many_requests') {
                showFormAlert(requestForm, 'errors.too_many_requests');
                return;
            }
            handleFormError(requestForm, error);
        }
    });
}

function validatePasswords(password, confirmation) {
    let valid = true;
    const bytes = new TextEncoder().encode(password).length;
    if (!password) {
        showFieldError(resetForm, 'password', 'required');
        valid = false;
    } else if (password.length < 8 || password.length > 64 || bytes > 72) {
        showFieldError(resetForm, 'password', 'invalid_length');
        valid = false;
    }
    if (!confirmation) {
        showFieldError(resetForm, 'passwordConfirmation', 'required');
        valid = false;
    } else if (password && confirmation !== password) {
        showFieldError(resetForm, 'passwordConfirmation', 'password_mismatch');
        valid = false;
    }
    return valid;
}

async function submitReset(event) {
    event.preventDefault();
    const button = resetForm.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(resetForm);
    const password = resetForm.elements.password.value;
    const passwordConfirmation = resetForm.elements.passwordConfirmation.value;
    if (!validatePasswords(password, passwordConfirmation)) {
        resetForm.querySelector('[aria-invalid="true"]')?.focus();
        return;
    }
    await runBusy(button, async () => {
        try {
            await services.confirmPasswordReset({ token, password, passwordConfirmation });
            resetForm.reset();
            forgetToken();
            if (account) {
                account = null;
                setAccount(null);
            }
            show('reset-done');
        } catch (error) {
            if (LINK_ERRORS.includes(error.code)) {
                showInvalid(error.code);
                return;
            }
            handleFormError(resetForm, error);
        }
    });
}

async function openReset() {
    show('reset-checking');
    renderState(document.getElementById('reset-checking'), 'loading', { loadingKey: 'passwordReset.reset.checking' });
    try {
        await services.checkPasswordReset(token);
    } catch (error) {
        if (LINK_ERRORS.includes(error.code)) {
            showInvalid(error.code);
            return;
        }
    }
    show('reset-form-card');
    resetForm.elements.password.focus();
}

async function start() {
    account = await initPage({ active: 'auth' });
    translate(document.querySelector('main'));
    requestForm.addEventListener('submit', submitRequest);
    resetForm.addEventListener('submit', submitReset);
    document.getElementById('reset-again').addEventListener('click', openRequest);
    document.getElementById('reset-request-new').addEventListener('click', openRequest);
    window.addEventListener('hashchange', () => {
        const next = readToken();
        if (next && next !== token) {
            token = next;
            openReset();
        }
    });
    token = readToken();
    if (token) {
        await openReset();
    } else {
        show('reset-request');
    }
}

start();