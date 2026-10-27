import { initPage } from './layout.js';
import { services } from './services.js';
import { getLanguage, setText, t } from './i18n.js';
import { icon, runBusy, clearFieldErrors, showFieldError, handleFormError, showFormAlert, notifyError } from './ui.js';

const query = new URLSearchParams(window.location.search);
const page = document.body.dataset.authPage;
const loginForm = document.getElementById('login-form');
const registerForm = document.getElementById('register-form');

function safeNext(fallback = '/') {
    const next = query.get('next');
    if (!next) return fallback;
    try {
        const url = new URL(next, window.location.origin);
        if (url.origin !== window.location.origin) return fallback;
        if (url.pathname === '/auth.html' && url.searchParams.get('mode') === 'vehicle') return '/profile.html#vehicle';
        if (['/auth.html', '/login.html', '/register.html'].includes(url.pathname)) return fallback;
        return `${url.pathname}${url.search}${url.hash}`;
    } catch {
        return fallback;
    }
}

function authLink(mode) {
    const next = safeNext('');
    return `/${mode}.html${next ? `?${new URLSearchParams({ next })}` : ''}`;
}

function redirectLegacyPage() {
    if (query.get('mode') === 'vehicle') {
        const next = safeNext('');
        window.location.replace(`/profile.html${next ? `?${new URLSearchParams({ next })}` : ''}#vehicle`);
        return;
    }
    window.location.replace(authLink(query.get('mode') === 'register' ? 'register' : 'login'));
}

function isEmail(value) {
    return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value);
}

function checkEmail(form, email) {
    if (!email || !isEmail(email) || email.length > 254) {
        showFieldError(form, 'email', email ? 'invalid_email' : 'required');
        return false;
    }
    return true;
}

function checkPassword(form, password, confirmation) {
    let valid = true;
    if (!password || password.length < 8 || password.length > 64 || new TextEncoder().encode(password).length > 72) {
        showFieldError(form, 'password', password ? 'invalid_length' : 'required');
        valid = false;
    }
    if (!confirmation || confirmation !== password) {
        showFieldError(form, 'passwordConfirmation', confirmation ? 'password_mismatch' : 'required');
        valid = false;
    }
    return valid;
}

async function submitLogin(event) {
    event.preventDefault();
    const button = loginForm.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(loginForm);
    const email = loginForm.elements.email.value.trim().toLowerCase();
    const password = loginForm.elements.password.value;
    let valid = checkEmail(loginForm, email);
    if (!password) {
        showFieldError(loginForm, 'password', 'required');
        valid = false;
    }
    if (!valid) {
        loginForm.querySelector('[aria-invalid="true"]')?.focus();
        return;
    }
    await runBusy(button, async () => {
        try {
            await services.login(email, password);
            window.location.href = safeNext();
        } catch (error) {
            if (error.code === 'invalid_credentials') {
                showFormAlert(loginForm, 'errors.invalid_credentials');
                loginForm.elements.password.focus();
            } else {
                handleFormError(loginForm, error);
            }
        }
    });
}

async function submitRegister(event) {
    event.preventDefault();
    const button = registerForm.querySelector('[type="submit"]');
    if (button.disabled) return;
    clearFieldErrors(registerForm);
    const fields = registerForm.elements;
    const body = {
        name: fields.name.value.trim(),
        email: fields.email.value.trim().toLowerCase(),
        password: fields.password.value,
        passwordConfirmation: fields.passwordConfirmation.value,
        language: getLanguage(),
        phone: null,
        vehicle: null
    };
    let valid = checkEmail(registerForm, body.email);
    if (!body.name || body.name.length > 100) {
        showFieldError(registerForm, 'name', body.name ? 'too_long' : 'required');
        valid = false;
    }
    if (!checkPassword(registerForm, body.password, body.passwordConfirmation)) valid = false;
    if (!valid) {
        registerForm.querySelector('[aria-invalid="true"]')?.focus();
        return;
    }
    await runBusy(button, async () => {
        try {
            await services.register(body);
            window.location.href = safeNext();
        } catch (error) {
            handleFormError(registerForm, error);
        }
    });
}

function bindPasswordToggles() {
    document.querySelectorAll('[data-password-toggle]').forEach(button => {
        const input = document.getElementById(button.dataset.passwordToggle);
        button.append(icon('eye'));
        button.addEventListener('click', () => {
            const visible = input.type === 'password';
            input.type = visible ? 'text' : 'password';
            button.setAttribute('aria-pressed', String(visible));
            button.dataset.i18nAria = visible ? 'authUi.hidePassword' : 'authUi.showPassword';
            button.setAttribute('aria-label', t(button.dataset.i18nAria));
            input.focus({ preventScroll: true });
        });
    });
}

async function start() {
    const account = await initPage({ active: 'auth' });
    const updateTitle = () => { document.title = `${t(`authUi.${page}Title`)} · SaparGo`; };
    updateTitle();
    document.addEventListener('sapargo:language', updateTitle);
    if (account) {
        document.getElementById('auth-card').hidden = true;
        document.getElementById('signed-in').hidden = false;
        setText(document.getElementById('signed-in-title'), 'auth.signedIn.title', { name: account.name });
        document.getElementById('signed-in-continue').href = safeNext();
        document.getElementById('switch-account').addEventListener('click', event => runBusy(event.currentTarget, async () => {
            try {
                await services.logout();
                window.location.reload();
            } catch (error) {
                notifyError(error);
            }
        }));
        return;
    }
    document.querySelectorAll('[data-auth-link]').forEach(link => { link.href = authLink(link.dataset.authLink); });
    bindPasswordToggles();
    loginForm?.addEventListener('submit', submitLogin);
    registerForm?.addEventListener('submit', submitRegister);
}

if (page === 'redirect') redirectLegacyPage();
else start();
