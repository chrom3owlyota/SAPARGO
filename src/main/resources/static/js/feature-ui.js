import { h } from './ui.js';
import { appIcon } from './icons.js';

export function pendingCard(feature, iconName = 'clock') {
    return h('section', { class: 'sg-card account-pending', role: 'status' },
        h('span', { class: 'account-pending__icon', 'aria-hidden': 'true' }, appIcon(iconName, 32)),
        h('h2', { class: 'account-pending__title', i18n: `future.${feature}.pendingTitle` }),
        h('p', { class: 'account-pending__text', i18n: `future.${feature}.pendingText` }),
        h('a', { class: 'sg-btn sg-btn--outline', href: '/', i18n: 'future.backHome' }));
}

export function signInCard() {
    const next = window.location.pathname + window.location.search;
    return h('section', { class: 'sg-card account-pending' },
        h('span', { class: 'account-pending__icon', 'aria-hidden': 'true' }, appIcon('user', 32)),
        h('h2', { class: 'account-pending__title', i18n: 'future.signInTitle' }),
        h('p', { class: 'account-pending__text', i18n: 'future.signInText' }),
        h('a', { class: 'sg-btn sg-btn--primary', href: `/login.html?next=${encodeURIComponent(next)}`, i18n: 'nav.login' }));
}

export function safeDestination(value) {
    if (typeof value !== 'string' || !value.startsWith('/') || value.startsWith('//')) return null;
    try {
        const destination = new URL(value, window.location.origin);
        const allowed = ['/', '/index.html', '/details.html', '/profile.html', '/user.html'];
        return destination.origin === window.location.origin && allowed.includes(destination.pathname)
            ? destination.pathname + destination.search + destination.hash : null;
    } catch {
        return null;
    }
}

export function formField(name, labelKey, options = {}) {
    const { type = 'text', helpKey, ...attributes } = options;
    const id = `feature-${name}`;
    const control = h('input', { id, name, type, class: 'sg-input', ...attributes });
    const field = h('div', { class: 'sg-field' },
        h('label', { class: 'sg-label', for: id, i18n: labelKey }), control);
    if (helpKey) {
        const help = h('p', { class: 'account-form__help', id: `${id}-help`, i18n: helpKey });
        control.setAttribute('aria-describedby', help.id);
        field.append(help);
    }
    return { field, control };
}
