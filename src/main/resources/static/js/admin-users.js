import { initPage } from './layout.js';
import { services } from './services.js';
import { translate } from './i18n.js';
import { h, icon, avatar, dateTimeEl, renderState, readQuery, runBusy } from './ui.js';

const PAGE_SIZE = 20;

const root = document.getElementById('admin-root');
const state = { query: readQuery().get('q')?.trim() || '', page: 0, token: 0 };

const input = h('input', {
    class: 'sg-input', id: 'admin-search', name: 'q', type: 'search', maxlength: '100',
    autocomplete: 'off', 'data-i18n-placeholder': 'admin.searchPlaceholder'
});
const reset = h('button', { type: 'button', class: 'sg-btn sg-btn--ghost', i18n: 'admin.reset', hidden: true });
const form = h('form', { class: 'admin-search', role: 'search', novalidate: true },
    h('label', { class: 'sg-label', for: 'admin-search', i18n: 'admin.searchLabel' }),
    h('div', { class: 'admin-search__row' },
        input,
        h('button', { type: 'submit', class: 'sg-btn sg-btn--primary' }, icon('search'), h('span', { i18n: 'admin.search' })),
        reset));
const summary = h('p', { class: 'sg-muted admin-summary', 'aria-live': 'polite' });
const list = h('ul', { class: 'admin-list' });
const message = h('div');
const more = h('button', { type: 'button', class: 'sg-btn sg-btn--outline', i18n: 'feed.loadMore', hidden: true });

function roleChips(roles) {
    return h('span', { class: 'admin-roles' },
        roles.map(role => h('span', { class: `sg-chip${role === 'ADMIN' ? ' sg-chip--dark' : ''}`, i18n: `profile.roles.${role}` })));
}

function userRow(user) {
    const href = `/admin-user.html?id=${encodeURIComponent(user.id)}`;
    return h('li', {},
        h('a', { class: 'sg-card admin-user', href },
            avatar(user.name),
            h('span', { class: 'admin-user__main' },
                h('strong', { class: 'admin-user__name', text: user.name }),
                h('span', { class: 'admin-user__line', text: user.email }),
                user.phone
                    ? h('span', { class: 'admin-user__line', text: user.phone })
                    : h('span', { class: 'admin-user__line sg-muted', i18n: 'admin.noPhone' }),
                h('span', { class: 'admin-user__meta' },
                    roleChips(user.roles),
                    h('span', { class: 'sg-muted', i18n: user.hasVehicle ? 'admin.vehicleYes' : 'admin.vehicleNo' }))),
            h('span', { class: 'admin-user__side' },
                h('span', { class: 'sg-muted admin-user__date' }, h('span', { i18n: 'admin.registered' }), ' ',
                    dateTimeEl(user.createdAt, 'date', 'span')),
                icon('chevron-right'))));
}

function syncUrl() {
    const params = new URLSearchParams(window.location.search);
    if (state.query) params.set('q', state.query);
    else params.delete('q');
    const search = params.toString();
    history.replaceState(null, '', `${window.location.pathname}${search ? `?${search}` : ''}`);
}

async function loadPage({ append = false } = {}) {
    const token = ++state.token;
    if (!append) {
        state.page = 0;
        list.replaceChildren();
        summary.textContent = '';
        more.hidden = true;
        renderState(message, 'loading');
        translate(message);
    }
    try {
        const result = await services.adminUsers({ q: state.query, page: state.page, size: PAGE_SIZE });
        if (token !== state.token) return;
        message.replaceChildren();
        message.removeAttribute('aria-busy');
        list.append(...result.items.map(userRow));
        summary.replaceChildren(h('span', { i18n: 'admin.found', i18nParams: { count: result.totalElements } }));
        if (!result.totalElements) {
            renderState(message, 'empty', state.query
                ? { icon: 'users', titleKey: 'admin.emptyTitle', textKey: 'admin.emptyText' }
                : { icon: 'users', titleKey: 'admin.noUsersTitle' });
        }
        more.hidden = (state.page + 1) * PAGE_SIZE >= result.totalElements;
        state.page++;
        translate(root);
    } catch (error) {
        if (token !== state.token) return;
        renderState(message, 'error', {
            textKey: error.status === 400 ? 'admin.invalidQuery' : 'states.errorText',
            onRetry: () => loadPage({ append })
        });
        translate(message);
    }
}

function search(query) {
    state.query = query.trim();
    input.value = state.query;
    reset.hidden = !state.query;
    syncUrl();
    void loadPage();
}

function render() {
    root.replaceChildren(
        h('div', { class: 'admin__head' },
            h('p', { class: 'admin__eyebrow', i18n: 'nav.admin' }),
            h('h1', { i18n: 'admin.title' }),
            h('p', { class: 'sg-muted', i18n: 'admin.lead' })),
        h('section', { class: 'sg-card sg-card--pad admin__panel' }, form, summary),
        h('section', { class: 'admin__results', 'aria-live': 'polite' }, list, message,
            h('div', { class: 'admin__more' }, more)));
    input.value = state.query;
    reset.hidden = !state.query;
    translate(root);
}

form.addEventListener('submit', event => {
    event.preventDefault();
    search(input.value);
});
reset.addEventListener('click', () => {
    search('');
    input.focus();
});
more.addEventListener('click', () => runBusy(more, () => loadPage({ append: true })));

async function start() {
    await initPage({ active: 'admin' });
    document.title = 'SaparGO · Admin';
    render();
    await loadPage();
}

start();
