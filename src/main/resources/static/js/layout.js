import { initI18n, setLanguage, getLanguage, translate } from './i18n.js';
import { h, icon, avatar, notify, notifyError, runBusy } from './ui.js';
import { services, isDemo } from './services.js';

const NAV_ITEMS = [
    { key: 'home', href: '/', i18n: 'nav.home', icon: 'home' },
    { key: 'my', href: '/#my', i18n: 'nav.my', icon: 'list' },
    { key: 'create-trip', href: '/create.html?type=trip', i18n: 'nav.createTrip', icon: 'location' },
    { key: 'create-cargo', href: '/create.html?type=cargo', i18n: 'nav.createCargo', icon: 'album' }
];

let account = null;

function languageSwitch(extraClass = '') {
    return h('div', { class: `sg-lang ${extraClass}`, role: 'group', 'data-i18n-aria': 'language.label', 'aria-label': 'Язык' },
        h('button', { type: 'button', class: 'sg-lang__option', dataset: { language: 'ky' }, lang: 'ky', text: 'КЫР', 'aria-pressed': 'false' }),
        h('button', { type: 'button', class: 'sg-lang__option', dataset: { language: 'ru' }, lang: 'ru', text: 'РУС', 'aria-pressed': 'false' }));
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
        h('li', {}, h('a', { href: '/#my' }, icon('list'), h('span', { i18n: 'nav.my' })))
    ];
    if (!account.vehicle) {
        items.push(h('li', {}, h('a', { href: '/auth.html?mode=vehicle' }, icon('plus-circle'), h('span', { i18n: 'nav.addVehicle' }))));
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
                accountArea(),
                h('button', { type: 'button', class: 'sg-icon-btn sg-header__menu', 'uk-toggle': `target: #${offcanvasId}`, 'data-i18n-aria': 'nav.openMenu', 'aria-label': 'Меню' }, icon('menu')))),
        h('div', { id: offcanvasId, 'uk-offcanvas': 'flip: true; overlay: true' },
            h('div', { class: 'uk-offcanvas-bar sg-offcanvas' },
                h('button', { type: 'button', class: 'uk-offcanvas-close', 'uk-close': '', 'data-i18n-aria': 'common.close', 'aria-label': 'Закрыть' }),
                logo(),
                h('nav', { class: 'sg-offcanvas__nav', 'data-i18n-aria': 'nav.main', 'aria-label': 'Навигация' },
                    NAV_ITEMS.map(item => h('a', { class: `sg-offcanvas__link${item.key === active ? ' is-active' : ''}`, href: item.href },
                        icon(item.icon), h('span', { i18n: item.i18n })))),
                languageSwitch('sg-offcanvas__lang'))));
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
                        h('li', {}, h('a', { href: '/create.html?type=cargo', i18n: 'nav.createCargo' })))),
                h('div', {},
                    h('h2', { class: 'sg-footer__title', i18n: 'language.label' }),
                    languageSwitch('sg-footer__lang'))),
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

function syncLanguageWithAccount() {
    document.addEventListener('sapargo:language', event => {
        if (!account || account.language === event.detail.language) return;
        account.language = event.detail.language;
        services.updateLanguage(event.detail.language).catch(() => undefined);
    });
}

export async function initPage({ active } = {}) {
    await initI18n();
    const headerSlot = document.getElementById('site-header');
    const footerSlot = document.getElementById('site-footer');
    try {
        account = await services.getAccount();
    } catch {
        account = null;
    }
    if (account?.language && account.language !== getLanguage()) await setLanguage(account.language);
    headerSlot?.replaceWith(header(active));
    footerSlot?.replaceWith(footer());
    translate(document);
    syncLanguageWithAccount();
    document.body.classList.add('is-ready');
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
