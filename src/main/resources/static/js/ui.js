import { t, has, list, getLocale, setText } from './i18n.js';
import { appIcon } from './icons.js';

const TIME_ZONE = 'Asia/Bishkek';
const OFFSET_MS = 6 * 60 * 60 * 1000;

export function h(tag, options = {}, ...children) {
    const element = document.createElement(tag);
    const { class: className, text, i18n, i18nParams, dataset, on, ...attributes } = options;
    if (className) element.className = className;
    if (text !== undefined && text !== null) element.textContent = text;
    if (i18n) setText(element, i18n, i18nParams);
    if (dataset) Object.assign(element.dataset, dataset);
    if (on) Object.entries(on).forEach(([name, handler]) => element.addEventListener(name, handler));
    for (const [name, value] of Object.entries(attributes)) {
        if (value === false || value === null || value === undefined) continue;
        element.setAttribute(name, value === true ? '' : value);
    }
    appendChildren(element, children);
    return element;
}

function appendChildren(element, children) {
    for (const child of children.flat()) {
        if (child === null || child === undefined || child === false) continue;
        element.append(child instanceof Node ? child : document.createTextNode(String(child)));
    }
}

export function icon(name, ratio = 1) {
    const names = { location: 'pin', receiver: 'phone', nut: 'car', database: 'weight', 'sign-out': 'logout', plus: 'add' };
    return appIcon(names[name] || name, 20 * ratio);
}

function bishkekDayKey(date) {
    return new Date(date.getTime() + OFFSET_MS).toISOString().slice(0, 10);
}

export function todayKey() {
    return bishkekDayKey(new Date());
}

export function addDaysKey(dayKey, days) {
    const date = new Date(`${dayKey}T00:00:00Z`);
    date.setUTCDate(date.getUTCDate() + days);
    return date.toISOString().slice(0, 10);
}

export function formatDateTime(iso, style = 'datetime') {
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return '';
    const locale = getLocale();
    const time = new Intl.DateTimeFormat(locale, { timeZone: TIME_ZONE, hour: '2-digit', minute: '2-digit' }).format(date);
    if (style === 'time') return time;
    const key = bishkekDayKey(date);
    const today = todayKey();
    let day;
    if (key === today) day = t('date.today');
    else if (key === addDaysKey(today, 1)) day = t('date.tomorrow');
    else if (key === addDaysKey(today, -1)) day = t('date.yesterday');
    else {
        const local = new Date(date.getTime() + OFFSET_MS);
        day = t('date.dayMonth', {
            weekday: list('date.weekdays')[local.getUTCDay()],
            day: local.getUTCDate(),
            month: list('date.months')[local.getUTCMonth()]
        });
    }
    if (style === 'date') return day;
    return t('date.dayAtTime', { day, time });
}

export function formatNumber(value, maximumFractionDigits = 2) {
    const number = Number(value);
    if (!Number.isFinite(number)) return '';
    return new Intl.NumberFormat(getLocale(), { maximumFractionDigits }).format(number);
}

export function formatMoney(value) {
    return t('money.amount', { amount: formatNumber(value) });
}

export function dateTimeEl(iso, style = 'datetime', tag = 'time') {
    const element = h(tag, { dataset: { datetime: iso, format: style } });
    if (tag === 'time') element.setAttribute('datetime', iso);
    element.textContent = formatDateTime(iso, style);
    return element;
}

export function moneyEl(value, tag = 'span', className) {
    const element = h(tag, { class: className, dataset: { money: value } });
    element.textContent = formatMoney(value);
    return element;
}

export function refreshFormatted(root = document) {
    root.querySelectorAll('[data-datetime]').forEach(element => {
        element.textContent = formatDateTime(element.dataset.datetime, element.dataset.format);
    });
    root.querySelectorAll('[data-money]').forEach(element => {
        element.textContent = formatMoney(element.dataset.money);
    });
    root.querySelectorAll('[data-number]').forEach(element => {
        element.textContent = formatNumber(element.dataset.number, 3);
    });
}

document.addEventListener('sapargo:translate', event => refreshFormatted(event.detail.root));

const STATUS_TONES = {
    BOOKED: 'waiting', PUBLISHED: 'active', OPEN: 'active', PENDING: 'waiting', WAITING_PRICE: 'waiting', PRICE_OFFERED: 'waiting',
    CONFIRMED: 'success', ACCEPTED: 'success', DRIVER_SELECTED: 'success', COMPLETED: 'neutral',
    CANCELLED: 'muted', REJECTED: 'danger', NOT_SELECTED: 'muted', WITHDRAWN: 'muted', CLOSED: 'muted'
};

export function statusBadge(kind, status) {
    return h('span', { class: `sg-status sg-status--${STATUS_TONES[status] || 'neutral'}`, i18n: `status.${kind}.${status}` });
}

export function routeTitle(from, to, tag = 'h3', className = 'sg-route') {
    const sameLocality = from.localityKey && from.localityKey === to.localityKey;
    const name = place => (sameLocality ? place.label : place.localityName || place.label);
    return h(tag, { class: className },
        h('span', { text: name(from) }),
        icon('arrow-right'),
        h('span', { text: name(to) }));
}

export function errorKey(error) {
    const code = error?.code || 'request_failed';
    return has(`errors.${code}`) ? `errors.${code}` : 'errors.request_failed';
}

export function notify(key, status = 'success', params) {
    if (!window.UIkit) return;
    window.UIkit.notification({ message: escapeHtml(t(key, params)), status, pos: 'top-center', timeout: 4000 });
}

export function notifyError(error) {
    notify(errorKey(error), 'danger');
}

function escapeHtml(text) {
    const span = document.createElement('span');
    span.textContent = text;
    return span.innerHTML;
}

export async function confirmAction(key, params) {
    if (!window.UIkit) return window.confirm(t(key, params));
    try {
        await window.UIkit.modal.confirm(escapeHtml(t(key, params)), {
            i18n: { ok: t('common.yes'), cancel: t('common.no') }, stack: true
        });
        return true;
    } catch {
        return false;
    }
}

export function setBusy(button, busy) {
    if (!button) return;
    button.disabled = busy;
    button.classList.toggle('is-busy', busy);
    button.setAttribute('aria-busy', String(busy));
}

export async function runBusy(button, action) {
    if (button?.classList.contains('is-busy')) return undefined;
    setBusy(button, true);
    try {
        return await action();
    } finally {
        setBusy(button, false);
    }
}

function fieldContainer(form, name) {
    const control = form.querySelector(`[name="${CSS.escape(name)}"]`) || form.querySelector(`[data-field="${CSS.escape(name)}"]`);
    if (!control) return null;
    return { control, wrapper: control.closest('.sg-field') || control.parentElement };
}

export function showFieldError(form, name, code) {
    const target = fieldContainer(form, name);
    if (!target) return false;
    const { control, wrapper } = target;
    let message = wrapper.querySelector(':scope > .sg-field-error');
    if (!message) {
        message = h('p', { class: 'sg-field-error', id: `${control.id || name.replace(/\W/g, '-')}-error`, role: 'alert' });
        wrapper.append(message);
    }
    let messageKey = `fieldErrors.${name}.${code}`;
    if (!has(messageKey)) messageKey = `fieldErrors.${code}`;
    if (!has(messageKey)) messageKey = 'fieldErrors.invalid';
    setText(message, messageKey);
    wrapper.classList.add('has-error');
    if (control.matches('input, select, textarea')) {
        control.setAttribute('aria-invalid', 'true');
        control.setAttribute('aria-describedby', message.id);
    }
    return true;
}

export function clearFieldErrors(form) {
    form.querySelectorAll('.sg-field-error').forEach(element => element.remove());
    form.querySelectorAll('.has-error').forEach(element => element.classList.remove('has-error'));
    form.querySelectorAll('[aria-invalid]').forEach(element => {
        element.removeAttribute('aria-invalid');
        element.removeAttribute('aria-describedby');
    });
    const alert = form.querySelector('.sg-form-alert');
    if (alert) alert.hidden = true;
}

export function showFieldErrors(form, fieldErrors) {
    let first = null;
    for (const [name, code] of Object.entries(fieldErrors || {})) {
        if (showFieldError(form, name, code) && !first) first = name;
    }
    if (first) {
        const target = fieldContainer(form, first);
        target?.control.focus?.({ preventScroll: true });
        target?.wrapper.scrollIntoView({ block: 'center', behavior: 'smooth' });
    }
    return Boolean(first);
}

export function showFormAlert(form, key) {
    let alert = form.querySelector('.sg-form-alert');
    if (!alert) {
        alert = h('div', { class: 'sg-alert sg-alert--danger sg-form-alert', role: 'alert' });
        form.prepend(alert);
    }
    setText(alert, key);
    alert.hidden = false;
    alert.scrollIntoView({ block: 'center', behavior: 'smooth' });
}

export function handleFormError(form, error) {
    if (error?.fieldErrors && showFieldErrors(form, error.fieldErrors)) {
        showFormAlert(form, error.code === 'validation_failed' ? 'errors.validation_failed' : errorKey(error));
        return;
    }
    showFormAlert(form, errorKey(error));
}

export function renderState(container, state, options = {}) {
    container.replaceChildren();
    container.setAttribute('aria-busy', String(state === 'loading'));
    if (state === 'loading') {
        container.append(h('div', { class: 'sg-state sg-state--loading', role: 'status' },
            h('span', { 'uk-spinner': 'ratio: 1.2', 'aria-hidden': 'true' }),
            h('p', { i18n: options.loadingKey || 'states.loading' })));
        return;
    }
    const isError = state === 'error';
    const box = h('div', { class: `sg-state sg-state--${state}`, role: isError ? 'alert' : 'status' },
        h('span', { class: 'sg-state__icon' }, icon(isError ? 'warning' : options.icon || 'search', 1.6)),
        h('p', { class: 'sg-state__title', i18n: options.titleKey || (isError ? 'states.errorTitle' : 'states.emptyTitle') }),
        options.textKey ? h('p', { class: 'sg-state__text', i18n: options.textKey }) : null);
    if (options.action) box.append(options.action);
    if (isError && options.onRetry) {
        box.append(h('button', { type: 'button', class: 'sg-btn sg-btn--outline', i18n: 'states.retry', on: { click: options.onRetry } }));
    }
    container.append(box);
}

export function readQuery() {
    return new URLSearchParams(window.location.search);
}

export function initials(name) {
    return (name || '?').trim().charAt(0).toUpperCase() || '?';
}

export function avatar(name) {
    return h('span', { class: 'sg-avatar', 'aria-hidden': 'true', text: initials(name) });
}

export function normalizePhone(value) {
    return String(value || '').replace(/[\s()-]/g, '');
}

export function isValidPhone(value) {
    return /^\+[1-9]\d{7,14}$/.test(value);
}

export function bindStepper(root) {
    const input = root.querySelector('.sg-stepper__value');
    const buttons = root.querySelectorAll('[data-step]');
    const clamp = value => {
        const min = Number(input.min || 0);
        const max = input.max === '' ? Infinity : Number(input.max);
        return Math.min(Math.max(Number.isFinite(value) ? Math.round(value) : min, min), max);
    };
    const refresh = () => {
        const value = Number(input.value);
        buttons.forEach(button => {
            const step = Number(button.dataset.step);
            button.disabled = input.disabled || (step < 0 ? value <= Number(input.min || 0) : input.max !== '' && value >= Number(input.max));
        });
    };
    buttons.forEach(button => button.addEventListener('click', () => {
        input.value = clamp(Number(input.value) + Number(button.dataset.step));
        input.dispatchEvent(new Event('input', { bubbles: true }));
        refresh();
    }));
    input.addEventListener('change', () => {
        input.value = clamp(Number(input.value));
        input.dispatchEvent(new Event('input', { bubbles: true }));
        refresh();
    });
    input.addEventListener('input', refresh);
    refresh();
    return { refresh, setMax(max) { input.max = String(max); input.value = clamp(Number(input.value)); refresh(); } };
}

export function stepper({ name, id, value, min = 0, max, labelKey }) {
    return h('div', { class: 'sg-stepper' },
        h('button', { type: 'button', class: 'sg-stepper__btn', dataset: { step: '-1' }, 'data-i18n-aria': 'common.decrease', 'aria-label': '−' }, icon('minus')),
        h('input', { class: 'sg-stepper__value', type: 'number', inputmode: 'numeric', name, id, value: String(value), min: String(min), max: max === undefined ? null : String(max), step: '1', 'data-i18n-aria': labelKey }),
        h('button', { type: 'button', class: 'sg-stepper__btn', dataset: { step: '1' }, 'data-i18n-aria': 'common.increase', 'aria-label': '+' }, icon('plus')));
}

export function append(parent, ...children) {
    parent.append(...children.flat().filter(child => child !== null && child !== undefined && child !== false));
    return parent;
}
