import { initPage } from './layout.js';
import { t, getLanguage, setText } from './i18n.js';
import { h, clearFieldErrors, showFieldErrors, handleFormError, runBusy } from './ui.js';
import { appIcon } from './icons.js';
import { featureServices } from './features.js';
import { formField } from './feature-ui.js';

const account = await initPage({ active: 'login' });
const content = document.getElementById('feature-content');
const isReset = document.body.dataset.featurePage === 'reset-password';
const adapter = featureServices.passwordReset;
const back = document.getElementById('section-back');
back.href = '/login.html';
setText(back, 'future.password.backLogin');
setText(document.getElementById('section-lead'), isReset ? 'future.password.resetLead' : 'future.password.forgotLead');
const token = new URLSearchParams(window.location.search).get('token');
let cooldownUntil = 0;
let cooldownTimer;

if (isReset && (!token || token.length > 512 || /\s/.test(token))) {
    showMessage('future.password.invalidTitle', 'future.password.invalidText', '/forgot-password.html', 'future.password.newLink', 'lock');
} else {
    renderForm();
}

function showMessage(title, text, href, action, symbol) {
    content.replaceChildren(h('section', { class: 'sg-card account-pending', role: 'status' },
        h('span', { class: 'account-pending__icon', 'aria-hidden': 'true' }, appIcon(symbol, 32)),
        h('h2', { class: 'account-pending__title', i18n: title }),
        h('p', { class: 'account-pending__text', i18n: text }),
        h('a', { class: 'sg-btn sg-btn--primary', href, i18n: action })));
}

function renderForm() {
    const form = h('form', { class: 'account-form', novalidate: true });
    const card = h('div', { class: 'sg-card account-form__card' });
    const fields = h('div', { class: 'account-form__fields' });
    let email;
    let password;
    let confirmation;
    if (isReset) {
        password = passwordField('password', 'future.password.newPassword');
        confirmation = passwordField('passwordConfirmation', 'future.password.confirmPassword');
        fields.append(password.field, confirmation.field);
    } else {
        email = formField('email', 'fields.email', { type: 'email', autocomplete: 'email', maxlength: 254, required: true });
        email.control.value = account?.email || '';
        fields.append(email.field);
    }
    const submit = h('button', { type: 'submit', class: 'sg-btn sg-btn--primary', disabled: !adapter, i18n: isReset ? 'future.password.save' : 'future.password.send' });
    const feedback = h('div', { class: 'account-note', role: 'status', hidden: true });
    card.append(fields, feedback, h('div', { class: 'account-form__actions' }, submit,
        h('a', { class: 'sg-btn sg-btn--ghost', href: '/login.html', i18n: 'future.password.backLogin' })));
    if (!adapter) {
        const notice = h('p', { class: 'account-note', id: 'password-unavailable', i18n: 'future.password.unavailable' });
        submit.setAttribute('aria-describedby', notice.id);
        form.append(notice);
    }
    form.append(card);
    content.replaceChildren(form);
    form.addEventListener('submit', event => {
        event.preventDefault();
        if (!adapter || Date.now() < cooldownUntil) return;
        clearFieldErrors(form);
        const errors = {};
        if (isReset) {
            if (password.control.value.length < 8 || password.control.value.length > 64) errors.password = 'invalid_length';
            if (confirmation.control.value !== password.control.value) errors.passwordConfirmation = 'password_mismatch';
            if (!confirmation.control.value) errors.passwordConfirmation = 'required';
        } else {
            const value = email.control.value.trim();
            email.control.value = value;
            if (!value) errors.email = 'required';
            else if (!email.control.validity.valid || value.length > 254) errors.email = 'invalid_email';
        }
        if (Object.keys(errors).length) { showFieldErrors(form, errors); return; }
        runBusy(submit, async () => {
            try {
                if (isReset) {
                    await adapter.resetPassword({ token, password: password.control.value, passwordConfirmation: confirmation.control.value });
                    password.control.value = '';
                    confirmation.control.value = '';
                    window.history.replaceState(null, '', '/reset-password.html');
                    showMessage('future.password.savedTitle', 'future.password.savedText', '/login.html', 'nav.login', 'check');
                } else {
                    await adapter.requestReset({ email: email.control.value, language: getLanguage() });
                    setText(feedback, 'future.password.sentText');
                    feedback.hidden = false;
                    cooldownUntil = Date.now() + 60000;
                    updateCooldown();
                    clearInterval(cooldownTimer);
                    cooldownTimer = setInterval(updateCooldown, 1000);
                }
            } catch (error) {
                handleFormError(form, error);
            }
        }).finally(() => { if (!isReset) updateCooldown(); });
    });

    function updateCooldown() {
        const seconds = Math.max(0, Math.ceil((cooldownUntil - Date.now()) / 1000));
        submit.disabled = !adapter || seconds > 0;
        setText(submit, seconds > 0 ? 'future.password.resendAfter' : 'future.password.send', { seconds });
        if (!seconds) clearInterval(cooldownTimer);
    }
    document.addEventListener('sapargo:language', () => { if (!isReset) updateCooldown(); });
}

function passwordField(name, label) {
    const result = formField(name, label, { type: 'password', autocomplete: 'new-password', minlength: 8, maxlength: 64, required: true,
        helpKey: name === 'password' ? 'future.password.passwordHint' : undefined });
    const wrapper = h('div', { class: 'account-password' });
    result.control.replaceWith(wrapper);
    const toggle = h('button', { type: 'button', class: 'account-password__toggle', 'aria-pressed': 'false',
        'aria-label': t('future.password.show'), 'data-i18n-aria': 'future.password.show' }, appIcon('eye', 20));
    toggle.addEventListener('click', () => {
        const visible = result.control.type === 'password';
        result.control.type = visible ? 'text' : 'password';
        toggle.setAttribute('aria-pressed', String(visible));
        toggle.dataset.i18nAria = visible ? 'future.password.hide' : 'future.password.show';
        toggle.setAttribute('aria-label', t(toggle.dataset.i18nAria));
    });
    wrapper.append(result.control, toggle);
    return result;
}

