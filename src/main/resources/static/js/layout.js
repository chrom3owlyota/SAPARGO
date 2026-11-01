import { initI18n, setLanguage, getLanguage, translate } from './i18n.js';
import { h, icon, avatar, notify, notifyError, runBusy, renderState } from './ui.js';
import { services, isDemo } from './services.js';
import { notificationBell } from './notifications.js';

const NAV_ITEMS = [
    { key: 'create-free-transport', href: '/create.html?type=free-transport', i18n: 'freeTransport.publish', icon: 'nut' },
    { key: 'home', href: '/', i18n: 'nav.home', icon: 'home' },
    { key: 'my', href: '/#my', i18n: 'nav.my', icon: 'list' },
    { key: 'create-trip', href: '/create.html?type=trip', i18n: 'nav.createTrip', icon: 'location' },
    { key: 'create-cargo', href: '/create.html?type=cargo', i18n: 'nav.createCargo', icon: 'album' },
    { key: 'create-parcel', href: '/create.html?type=parcel', i18n: 'nav.createParcel', icon: 'bag' }
];

const PUBLISH_ITEMS = [
    { type: 'ride', icon: 'user' },
    { type: 'parcel', icon: 'bag' },
    { type: 'trip', icon: 'location' },
    { type: 'cargo', icon: 'album' },
    { type: 'free-transport', icon: 'nut', title: 'freeTransport.publish', text: 'freeTransport.publishLead' }
];

let account = null;

function isAdmin() {
    return Boolean(account?.roles?.includes('ADMIN'));
}

function languageSwitch(extraClass = '') {
    return h('div', { class: `sg-lang ${extraClass}`, role: 'group', 'data-i18n-aria': 'language.label', 'aria-label': 'Язык' },
        h('button', { type: 'button', class: 'sg-lang__option', dataset: { language: 'ky' }, lang: 'ky', text: 'КЫР', 'aria-pressed': 'false' }),
        h('button', { type: 'button', class: 'sg-lang__option', dataset: { language: 'ru' }, lang: 'ru', text: 'РУС', 'aria-pressed': 'false' }));
}

function layoutSwitch(extraClass = '') {
    const choices = window.sapargoLayout?.choices || [];
    return h('div', { class: `sg-segmented sg-layout-switch ${extraClass}`, role: 'group', 'data-i18n-aria': 'layout.label', 'aria-label': 'Версия сайта' },
        choices.map(choice => h('button', {
            type: 'button',
            class: 'sg-segmented__option',
            dataset: { layoutChoice: choice },
            i18n: `layout.${choice}`,
            'aria-pressed': 'false'
        })));
}

function syncLayoutSwitches() {
    const choice = window.sapargoLayout?.getChoice();
    document.querySelectorAll('button[data-layout-choice]').forEach(button => {
        const active = button.dataset.layoutChoice === choice;
        button.classList.toggle('is-active', active);
        button.setAttribute('aria-pressed', String(active));
    });
}

function bindLayoutSwitches() {
    document.addEventListener('click', event => {
        const button = event.target.closest('button[data-layout-choice]');
        if (!button) return;
        window.sapargoLayout?.setChoice(button.dataset.layoutChoice);
        syncLayoutSwitches();
    });
    document.addEventListener('sapargo:layout', syncLayoutSwitches);
    syncLayoutSwitches();
}

function publishSheet() {
    const sheet = h('dialog', { class: 'sg-sheet', id: 'sg-publish-sheet', 'aria-labelledby': 'sg-publish-sheet-title' },
        h('div', { class: 'sg-sheet__body' },
            h('span', { class: 'sg-sheet__grab', 'aria-hidden': 'true' }),
            h('div', { class: 'sg-sheet__head' },
                h('h2', { class: 'sg-sheet__title', id: 'sg-publish-sheet-title', i18n: 'nav.publishSheet' }),
                h('button', { type: 'button', class: 'sg-icon-btn', 'data-sheet-close': '', 'data-i18n-aria': 'common.close', 'aria-label': 'Закрыть' }, icon('close'))),
            h('nav', { class: 'sg-sheet__list', 'data-i18n-aria': 'nav.publish', 'aria-label': 'Разместить' },
                PUBLISH_ITEMS.map(item => h('a', { class: 'sg-sheet__item', href: `/create.html?type=${item.type}` },
                    h('span', { class: 'sg-sheet__icon' }, icon(item.icon)),
                    h('span', { class: 'sg-sheet__text' },
                        h('strong', { i18n: item.title || `feed.publish.${item.type}.title` }),
                        h('span', { i18n: item.text || `feed.publish.${item.type}.text` })),
                    icon('chevron-right'))))));
    sheet.addEventListener('click', event => {
        if (event.target === sheet || event.target.closest('[data-sheet-close]')) sheet.close();
    });
    return sheet;
}

function focusSearch() {
    const form = document.getElementById('search-form');
    if (!form) return false;
    form.scrollIntoView({ behavior: 'smooth', block: 'start' });
    const area = document.getElementById('search-free-area');
    const input = area && area.getClientRects().length ? area : document.getElementById('search-from');
    input?.focus({ preventScroll: true });
    return true;
}

function bottomNav(active) {
    const sheet = publishSheet();
    const link = (key, href, i18n, iconName) => h('a', {
        class: `sg-bottom-nav__link${key === active ? ' is-active' : ''}`,
        href,
        'aria-current': key === active ? 'page' : null
    }, icon(iconName), h('span', { i18n }));
    const search = link('search', '/#search', 'nav.search', 'search');
    search.addEventListener('click', event => {
        if (window.location.pathname === '/' && focusSearch()) event.preventDefault();
    });
    const publish = h('button', { type: 'button', class: 'sg-bottom-nav__publish', 'data-i18n-aria': 'nav.publish', 'aria-label': 'Разместить', 'aria-haspopup': 'dialog' }, icon('plus', 1.2));
    publish.addEventListener('click', () => sheet.showModal());
    return h('div', { class: 'sg-bottom' },
        h('nav', { class: 'sg-bottom-nav', 'data-i18n-aria': 'nav.main', 'aria-label': 'Навигация' },
            link('home', '/', 'nav.home', 'home'),
            search,
            publish,
            link('my', '/#my', 'nav.my', 'list'),
            account
                ? link('profile', '/profile.html', 'nav.profile', 'user')
                : link('login', loginHref(), 'nav.login', 'sign-in')),
        sheet);
}

function logo() {
    return h('a', { class: 'sg-logo', href: '/' },
        h('span', { class: 'sg-logo__mark', 'aria-hidden': 'true', text: 'S' }),
        h('span', { class: 'sg-logo__text', text: 'SaparGo' }));
}

function navLinks(active, className) {
    return NAV_ITEMS.filter(item => !item.key.startsWith('create')).map(item =>
        h('a', { class: `${className}${item.key === active ? ' is-active' : ''}`, href: item.href, 'aria-current': item.key === active ? 'page' : null },
            h('span', { i18n: item.i18n })));
}

function accountArea() {
    const area = h('div', { class: 'sg-account', id: 'sg-account' });
    fillAccountArea(area);
    return area;
}

function loginHref() {
    const next = window.location.pathname + window.location.search + window.location.hash;
    const params = new URLSearchParams({ mode: 'login' });
    if (!window.location.pathname.startsWith('/auth.html')) params.set('next', next);
    return `/auth.html?${params}`;
}

async function doLogout(button) {
    await runBusy(button, async () => {
        try {
            await services.logout();
            notify('auth.loggedOut');
            window.location.href = '/';
        } catch (error) {
            notifyError(error);
        }
    });
}

function accountMenuItems() {
    const items = [
        h('li', { class: 'sg-menu__head' },
            h('strong', { text: account.name }),
            h('span', { class: 'sg-muted', text: account.email })),
        h('li', {}, h('a', { href: '/profile.html' }, icon('user'), h('span', { i18n: 'nav.profile' }))),
        h('li', {}, h('a', { href: '/#my' }, icon('list'), h('span', { i18n: 'nav.my' })))
    ];
    if (!account.vehicle) {
        items.push(h('li', {}, h('a', { href: '/profile.html#vehicle' }, icon('plus-circle'), h('span', { i18n: 'nav.addVehicle' }))));
    }
    if (isAdmin()) {
        items.push(h('li', {}, h('a', { href: '/admin.html' }, icon('cog'), h('span', { i18n: 'nav.admin' }))));
    }
    const logoutButton = h('button', { type: 'button', class: 'sg-menu__button' }, icon('sign-out'), h('span', { i18n: 'nav.logout' }));
    logoutButton.addEventListener('click', () => doLogout(logoutButton));
    items.push(h('li', {}, logoutButton));
    return items;
}

function fillAccountArea(area) {
    area.replaceChildren();
    if (!account) {
        area.append(h('a', { class: 'sg-btn sg-btn--ghost sg-account__login', href: loginHref() },
            icon('user'), h('span', { i18n: 'nav.login' })));
        return;
    }
    const toggle = h('button', { type: 'button', class: 'sg-account__toggle', 'data-i18n-aria': 'nav.accountMenu', 'aria-label': 'Аккаунт' }, avatar(account.name));
    const dropdown = h('div', { class: 'sg-dropdown', 'uk-dropdown': 'mode: click; pos: bottom-right; offset: 8' },
        h('ul', { class: 'sg-menu' }, accountMenuItems()));
    area.append(toggle, dropdown);
}

function header(active) {
    const offcanvasId = 'sg-offcanvas';
    return h('header', { class: 'sg-header' },
        h('div', { class: 'sg-container sg-header__inner' },
            logo(),
            h('nav', { class: 'sg-nav', 'data-i18n-aria': 'nav.main', 'aria-label': 'Навигация' }, navLinks(active, 'sg-nav__link')),
            h('div', { class: 'sg-header__actions' },
                languageSwitch('sg-header__lang'),
                h('a', { class: 'sg-btn sg-btn--primary sg-header__publish', href: '/create.html?type=trip' },
                    icon('plus'), h('span', { i18n: 'nav.publish' })),
                account ? notificationBell() : null,
                accountArea(),
                h('button', { type: 'button', class: 'sg-icon-btn sg-header__menu', 'uk-toggle': `target: #${offcanvasId}`, 'data-i18n-aria': 'nav.openMenu', 'aria-label': 'Меню' }, icon('menu')))),
        h('div', { id: offcanvasId, 'uk-offcanvas': 'flip: true; overlay: true' },
            h('div', { class: 'uk-offcanvas-bar sg-offcanvas' },
                h('button', { type: 'button', class: 'uk-offcanvas-close', 'uk-close': '', 'data-i18n-aria': 'common.close', 'aria-label': 'Закрыть' }),
                logo(),
                h('nav', { class: 'sg-offcanvas__nav', 'data-i18n-aria': 'nav.main', 'aria-label': 'Навигация' },
                    NAV_ITEMS.map(item => h('a', { class: `sg-offcanvas__link${item.key === active ? ' is-active' : ''}`, href: item.href },
                        icon(item.icon), h('span', { i18n: item.i18n }))),
                    account ? h('a', { class: `sg-offcanvas__link${active === 'profile' ? ' is-active' : ''}`, href: '/profile.html' },
                        icon('user'), h('span', { i18n: 'nav.profile' })) : null,
                    isAdmin() ? h('a', { class: `sg-offcanvas__link${active === 'admin' ? ' is-active' : ''}`, href: '/admin.html' },
                        icon('cog'), h('span', { i18n: 'nav.admin' })) : null,
                    account ? h('button', {
                        type: 'button', class: 'sg-menu__button sg-offcanvas__link',
                        on: { click: event => doLogout(event.currentTarget) }
                    }, icon('sign-out'), h('span', { i18n: 'nav.logout' })) : null),
                languageSwitch('sg-offcanvas__lang'),
                h('p', { class: 'sg-offcanvas__label', i18n: 'layout.label' }),
                layoutSwitch('sg-offcanvas__layout'))));
}

function footer() {
    const demo = isDemo ? h('div', { class: 'sg-footer__demo' },
        h('span', { i18n: 'demo.notice' }),
        h('button', { type: 'button', class: 'sg-link-btn', i18n: 'demo.reset', on: { click: resetDemo } })) : null;
    return h('footer', { class: 'sg-footer' },
        h('div', { class: 'sg-container' },
            h('div', { class: 'sg-footer__grid' },
                h('div', { class: 'sg-footer__about' }, logo(), h('p', { i18n: 'footer.about' })),
                h('div', {},
                    h('h2', { class: 'sg-footer__title', i18n: 'footer.service' }),
                    h('ul', { class: 'sg-footer__links' },
                        h('li', {}, h('a', { href: '/', i18n: 'footer.feed' })),
                        h('li', {}, h('a', { href: '/create.html?type=trip', i18n: 'nav.createTrip' })),
                        h('li', {}, h('a', { href: '/create.html?type=cargo', i18n: 'nav.createCargo' })),
                        h('li', {}, h('a', { href: '/create.html?type=parcel', i18n: 'nav.createParcel' })))),
                h('div', {},
                    h('h2', { class: 'sg-footer__title', i18n: 'language.label' }),
                    languageSwitch('sg-footer__lang'),
                    h('h2', { class: 'sg-footer__title sg-footer__title--spaced', i18n: 'layout.label' }),
                    layoutSwitch('sg-footer__layout'))),
            demo,
            h('p', { class: 'sg-footer__copy', text: '© 2026 SaparGo' })));
}

function resetDemo() {
    try {
        sessionStorage.removeItem('sapargo.demo.state');
    } catch {
        return;
    }
    window.location.href = '/';
}

async function loadAccount() {
    try {
        return await services.getAccount();
    } catch {
        const main = document.querySelector('main');
        const wasHidden = main?.hidden;
        if (main) main.hidden = true;
        const notice = h('div', { class: 'sg-container', id: 'account-load-error' });
        document.body.insertBefore(notice, main || document.body.firstChild);
        return new Promise(resolve => {
            const showError = () => renderState(notice, 'error', {
                titleKey: 'accountState.loadError',
                textKey: 'accountState.loadRetry',
                onRetry: retry
            });
            const retry = async () => {
                renderState(notice, 'loading');
                try {
                    const loaded = await services.getAccount();
                    notice.remove();
                    if (main) main.hidden = wasHidden;
                    resolve(loaded);
                } catch {
                    showError();
                }
            };
            showError();
        });
    }
}

function syncLanguageWithAccount() {
    let pendingLanguage = null;
    let saving = false;
    let notice = null;

    const save = async language => {
        if (!account) return;
        if (!saving && !notice && account.language === language) return;
        pendingLanguage = language;
        if (saving) return;
        saving = true;
        while (pendingLanguage !== null) {
            const requested = pendingLanguage;
            pendingLanguage = null;
            notice?.querySelector('button')?.setAttribute('disabled', '');
            try {
                await services.updateLanguage(requested);
                account.language = requested;
                notice?.remove();
                notice = null;
            } catch {
                if (pendingLanguage !== null) continue;
                if (!notice) {
                    notice = h('div', { class: 'sg-container sg-save-notice', id: 'language-save-error', role: 'alert' },
                        h('p', { i18n: 'accountState.languageNotSaved' }),
                        h('button', { type: 'button', class: 'sg-btn sg-btn--outline', i18n: 'states.retry',
                            on: { click: () => save(getLanguage()) } }));
                    document.querySelector('main')?.before(notice);
                }
                notice.querySelector('button').removeAttribute('disabled');
            }
        }
        saving = false;
    };
    document.addEventListener('sapargo:language', event => save(event.detail.language));
}

export async function initPage({ active } = {}) {
    await initI18n();
    const headerSlot = document.getElementById('site-header');
    const footerSlot = document.getElementById('site-footer');
    account = await loadAccount();
    if (account?.language && account.language !== getLanguage()) await setLanguage(account.language);
    headerSlot?.replaceWith(header(active));
    footerSlot?.replaceWith(footer());
    document.body.append(bottomNav(active));
    translate(document);
    syncLanguageWithAccount();
    bindLayoutSwitches();
    document.body.classList.add('is-ready');
    if (window.location.hash === '#search') requestAnimationFrame(focusSearch);
    return account;
}

export function getAccount() {
    return account;
}

export function setAccount(next) {
    account = next;
    const area = document.getElementById('sg-account');
    if (area) {
        fillAccountArea(area);
        translate(area);
    }
}

export { loginHref };
