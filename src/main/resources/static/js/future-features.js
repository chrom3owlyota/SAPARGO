import { initPage } from './layout.js';
import { t, getLanguage, setText } from './i18n.js';
import { h, renderState, notifyError, runBusy, dateTimeEl, formatMoney } from './ui.js';
import { appIcon } from './icons.js';
import { featureServices, hasAdminAccess } from './features.js';
import { pendingCard, signInCard, safeDestination } from './feature-ui.js';

const pageName = document.body.dataset.featurePage;
const content = document.getElementById('feature-content');
const account = await initPage({ active: 'profile' });
setText(document.getElementById('section-lead'), `future.${pageName}.lead`);

if (!account) {
    content.replaceChildren(signInCard());
} else if (pageName === 'admin' && !hasAdminAccess(account)) {
    renderState(content, 'empty', { titleKey: 'future.admin.deniedTitle', textKey: 'future.admin.deniedText', icon: 'lock' });
} else if (!featureServices[pageName]) {
    content.replaceChildren(pendingCard(pageName, { notifications: 'bell', favorites: 'heart', admin: 'lock' }[pageName]));
} else {
    startSection(featureServices[pageName]);
}

function startSection(adapter) {
    const list = h('div', { class: 'account-list' });
    const navigation = h('nav', { class: 'account-page-nav', 'data-i18n-aria': 'future.pagination', 'aria-label': t('future.pagination') });
    const toolbar = h('div', { class: 'account-toolbar' });
    const state = { page: 0, size: 12, unreadOnly: false, query: '' };
    let request = 0;
    content.replaceChildren(toolbar, list, navigation);

    if (pageName === 'notifications') {
        const choices = h('div', { class: 'sg-segmented', role: 'group', 'data-i18n-aria': 'future.notifications.filter', 'aria-label': t('future.notifications.filter') });
        for (const [unreadOnly, key] of [[false, 'all'], [true, 'unread']]) {
            const button = h('button', { class: 'sg-segmented__option', type: 'button', 'aria-pressed': String(!unreadOnly), i18n: `future.notifications.${key}` });
            button.addEventListener('click', () => {
                state.page = 0;
                state.unreadOnly = unreadOnly;
                choices.querySelectorAll('button').forEach(item => item.setAttribute('aria-pressed', String(item === button)));
                load();
            });
            choices.append(button);
        }
        toolbar.append(choices);
    }
    if (pageName === 'admin') {
        const input = h('input', { class: 'sg-input', type: 'search', id: 'admin-query', name: 'query', maxlength: 254 });
        const search = h('form', { class: 'admin-search' },
            h('div', { class: 'sg-field' }, h('label', { class: 'sg-label', for: input.id, i18n: 'future.admin.search' }), input),
            h('button', { type: 'submit', class: 'sg-btn sg-btn--primary', i18n: 'search.submit' }));
        search.addEventListener('submit', event => {
            event.preventDefault();
            state.query = input.value.trim();
            state.page = 0;
            load();
        });
        toolbar.append(search);
    }

    async function load() {
        const currentRequest = ++request;
        renderState(list, 'loading');
        navigation.replaceChildren();
        try {
            const result = await adapter.list({ ...state, language: getLanguage() });
            if (currentRequest !== request) return;
            if (!Array.isArray(result?.items) || !Number.isFinite(result.totalElements)) throw new Error('Invalid page');
            if (!result.items.length && state.page > 0) {
                state.page -= 1;
                return load();
            }
            list.setAttribute('aria-busy', 'false');
            if (!result.items.length) {
                renderState(list, 'empty', { titleKey: `future.${pageName}.emptyTitle`, textKey: `future.${pageName}.emptyText`, icon: pageName === 'favorites' ? 'heart' : 'mail' });
                return;
            }
            const row = pageName === 'notifications' ? notificationRow : pageName === 'favorites' ? favoriteRow : userRow;
            list.replaceChildren(...result.items.map(item => row(item, adapter, load, showUser)));
            const previous = h('button', { class: 'sg-btn sg-btn--outline sg-btn--sm', type: 'button', disabled: state.page === 0, i18n: 'future.previous' });
            const next = h('button', { class: 'sg-btn sg-btn--outline sg-btn--sm', type: 'button', disabled: (state.page + 1) * state.size >= result.totalElements, i18n: 'future.next' });
            previous.addEventListener('click', () => { state.page -= 1; load(); });
            next.addEventListener('click', () => { state.page += 1; load(); });
            navigation.append(previous,
                h('span', { class: 'account-page-nav__count', i18n: 'future.pageNumber', i18nParams: { page: state.page + 1 } }), next);
        } catch (error) {
            if (currentRequest === request) renderState(list, 'error', { onRetry: load });
        }
    }

    async function showUser(user) {
        const currentRequest = ++request;
        renderState(list, 'loading');
        navigation.replaceChildren();
        try {
            const details = await adapter.getUser(user.id);
            if (currentRequest !== request) return;
            const values = h('dl');
            const add = (key, value) => values.append(h('div', {}, h('dt', { i18n: key }), h('dd', { text: value || t('future.notSpecified') })));
            add('fields.name', details.name);
            add('fields.email', details.email);
            add('fields.phone', details.phone);
            if (details.vehicle) {
                add('vehicle.title', `${details.vehicle.brand || ''} ${details.vehicle.model || ''}`.trim());
                add('future.admin.vehicleType', details.vehicle.type ? t(`vehicleType.${details.vehicle.type}`) : '');
            }
            const back = h('button', { type: 'button', class: 'sg-btn sg-btn--outline', i18n: 'future.admin.backList', on: { click: load } });
            list.replaceChildren(h('section', { class: 'sg-card admin-detail' }, h('h2', { text: details.name }), values, back));
            list.setAttribute('aria-busy', 'false');
        } catch {
            if (currentRequest === request) renderState(list, 'error', { onRetry: () => showUser(user) });
        }
    }

    document.addEventListener('sapargo:language', load);
    load();
}

function notificationRow(item, adapter, reload) {
    const types = ['NEW_CARGO_OFFER', 'CARGO_OFFER_ACCEPTED', 'CARGO_OFFER_NOT_SELECTED'];
    const title = types.includes(item.type) ? `future.notifications.events.${item.type}` : 'future.notifications.title';
    const destination = safeDestination(item.href);
    const button = h('button', { type: 'button', class: 'sg-btn sg-btn--outline sg-btn--sm', i18n: destination ? 'future.open' : 'future.notifications.markRead' });
    button.addEventListener('click', () => runBusy(button, async () => {
        try {
            if (!item.read) await adapter.markRead(item.id);
            if (destination) window.location.assign(destination);
            else await reload();
        } catch (error) { notifyError(error); }
    }));
    const date = dateTimeEl(item.createdAt, 'datetime', 'time');
    date.className = 'account-row__date';
    return h('article', { class: `sg-card account-row${item.read ? '' : ' account-row--unread'}` },
        h('span', { class: 'account-row__icon', 'aria-hidden': 'true' }, appIcon('bell', 22)),
        h('div', { class: 'account-row__body' },
            h('h2', { class: 'account-row__title', i18n: title }),
            h('p', { class: 'account-row__text', text: item.message }),
            date,
            !item.read || destination ? h('div', { class: 'account-row__action' }, button) : null));
}

function favoriteRow(item, adapter, reload) {
    const destination = !item.unavailable && safeDestination(item.href);
    const remove = h('button', { type: 'button', class: 'sg-btn sg-btn--ghost sg-btn--sm', i18n: 'future.favorites.remove' });
    remove.addEventListener('click', () => runBusy(remove, async () => {
        try { await adapter.remove(item.id); await reload(); }
        catch (error) { notifyError(error); }
    }));
    return h('article', { class: `sg-card account-row${item.unavailable ? ' account-row--unavailable' : ''}` },
        h('div', { class: 'account-row__body' },
            h('div', { class: 'account-row__head' },
                h('h2', { class: 'account-row__title', text: item.title || t('future.favorites.unavailable') }),
                item.price !== null && item.price !== undefined ? h('strong', { text: formatMoney(item.price) }) : null),
            h('p', { class: 'account-row__text', text: item.unavailable ? t('future.favorites.unavailable') : item.statusLabel }),
            h('div', { class: 'account-row__action' },
                destination ? h('a', { class: 'sg-btn sg-btn--outline sg-btn--sm', href: destination, i18n: 'future.open' }) : null, remove)));
}

function userRow(item, adapter, reload, showUser) {
    const button = h('button', { type: 'button', class: 'sg-btn sg-btn--outline sg-btn--sm', i18n: 'future.open', on: { click: () => showUser(item) } });
    return h('article', { class: 'sg-card account-row' },
        h('span', { class: 'account-row__icon', 'aria-hidden': 'true' }, appIcon('user', 22)),
        h('div', { class: 'account-row__body' }, h('h2', { class: 'account-row__title', text: item.name }),
            h('p', { class: 'account-row__text', text: item.email }), h('div', { class: 'account-row__action' }, button)));
}
