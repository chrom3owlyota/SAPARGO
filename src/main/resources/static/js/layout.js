import { initI18n, setLanguage, getLanguage, translate } from './i18n.js';
import { h, avatar, notify, notifyError, runBusy, renderState } from './ui.js';
import { appIcon, hydrateIcons } from './icons.js';
import { services } from './services.js';
import { getRole, setRole } from './role-mode.js';

const NAV_ITEMS = [
    { key: 'home', href: '/', i18n: 'nav.home', icon: 'home' },
    { key: 'search', href: '/?view=search', i18n: 'nav.search', icon: 'search' },
    { key: 'create', href: '/create.html', i18n: 'nav.create', icon: 'plus' },
    { key: 'my', href: '/?view=my', i18n: 'nav.my', icon: 'inbox' },
    { key: 'profile', href: '/profile.html', i18n: 'nav.profile', icon: 'user' }
];

let account = null;
let activePage = 'home';

function languageSwitch(extraClass = '') {
    return h('div', { class: `sg-lang ${extraClass}`, role: 'group', 'data-i18n-aria': 'language.label' },
        h('button', { type: 'button', class: 'sg-lang__option', dataset: { language: 'ru' }, lang: 'ru', text: 'РУС', 'aria-pressed': 'false' }),
        h('button', { type: 'button', class: 'sg-lang__option', dataset: { language: 'ky' }, lang: 'ky', text: 'КЫР', 'aria-pressed': 'false' }));
}

function layoutSwitch(extraClass = '') {
    return h('div', { class: `sg-segmented sg-layout-switch ${extraClass}`, role: 'group', 'data-i18n-aria': 'layout.label' },
        (window.sapargoLayout?.choices || []).map(choice => h('button', {
            type: 'button', class: 'sg-segmented__option',
            dataset: { layoutChoice: choice }, i18n: `layout.${choice}`, 'aria-pressed': 'false'
        })));
}

function roleSwitch() {
    const wrapper = h('div', { class: 'sg-role', id: 'sg-role', hidden: !account?.vehicle });
    if (!account?.vehicle) return wrapper;
    const role = getRole(account);
    wrapper.append(h('div', { class: 'sg-segmented sg-role__options', role: 'group', 'data-i18n-aria': 'shell.role' },
        ['client', 'driver'].map(value => h('button', {
            type: 'button', class: `sg-segmented__option${role === value ? ' is-active' : ''}`,
            dataset: { roleChoice: value }, i18n: `shell.${value}`, 'aria-pressed': String(role === value)
        }))));
    return wrapper;
}

function syncLayoutSwitches() {
    const choice = window.sapargoLayout?.getChoice();
    document.querySelectorAll('button[data-layout-choice]').forEach(button => {
        const selected = button.dataset.layoutChoice === choice;
        button.classList.toggle('is-active', selected);
        button.setAttribute('aria-pressed', String(selected));
    });
}

function syncRoleSwitch() {
    const role = getRole(account);
    document.documentElement.dataset.role = role;
    document.querySelectorAll('button[data-role-choice]').forEach(button => {
        const selected = button.dataset.roleChoice === role;
        button.classList.toggle('is-active', selected);
        button.setAttribute('aria-pressed', String(selected));
    });
}

function bindPreferences() {
    document.addEventListener('click', event => {
        const layoutButton = event.target.closest('button[data-layout-choice]');
        if (layoutButton) window.sapargoLayout?.setChoice(layoutButton.dataset.layoutChoice);
        const roleButton = event.target.closest('button[data-role-choice]');
        if (roleButton) setRole(roleButton.dataset.roleChoice, account);
    });
    document.addEventListener('sapargo:layout', syncLayoutSwitches);
    document.addEventListener('sapargo:role', syncRoleSwitch);
    window.addEventListener('storage', event => {
        if (account?.id && event.key === `sapargo.role.${account.id}`) {
            document.dispatchEvent(new CustomEvent('sapargo:role', { detail: { role: getRole(account) } }));
        }
    });
    syncLayoutSwitches();
    syncRoleSwitch();
}

function navigation(className) {
    return NAV_ITEMS.map(item => h('a', {
        class: `${className}${item.key === activePage ? ' is-active' : ''}`, href: item.href,
        dataset: { nav: item.key }, 'aria-current': item.key === activePage ? 'page' : null
    }, appIcon(item.icon), h('span', { i18n: item.i18n })));
}

function bottomNav() {
    return h('div', { class: 'sg-bottom' },
        h('nav', { class: 'sg-bottom-nav', 'data-i18n-aria': 'nav.main' }, navigation('sg-bottom-nav__link')));
}

function logo() {
    return h('a', { class: 'sg-logo', href: '/', 'aria-label': 'SaparGo' },
        h('span', { class: 'sg-logo__text', text: 'SaparGo' }));
}

function loginHref() {
    const next = window.location.pathname + window.location.search + window.location.hash;
    const authPage = ['/auth.html', '/login.html', '/register.html', '/forgot-password.html', '/reset-password.html'];
    return authPage.includes(window.location.pathname) ? '/login.html' : `/login.html?${new URLSearchParams({ next })}`;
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
    if (!account) return [h('li', {}, h('a', { href: loginHref() }, appIcon('user'), h('span', { i18n: 'nav.login' })))];
    const items = [
        h('li', { class: 'sg-menu__head' }, h('strong', { text: account.name }), h('span', { class: 'sg-muted', text: account.email })),
        h('li', {}, h('a', { href: '/profile.html' }, appIcon('user'), h('span', { i18n: 'nav.profile' }))),
        h('li', {}, h('a', { href: '/?view=my' }, appIcon('inbox'), h('span', { i18n: 'nav.my' })))
    ];
    if (!account.vehicle) items.push(h('li', {}, h('a', { href: '/profile.html#vehicle' }, appIcon('car'), h('span', { i18n: 'shell.becomeDriver' }))));
    const logout = h('button', { type: 'button', class: 'sg-menu__button' }, appIcon('logout'), h('span', { i18n: 'nav.logout' }));
    logout.addEventListener('click', () => doLogout(logout));
    items.push(h('li', {}, logout));
    return items;
}

function accountArea() {
    const area = h('div', { class: 'sg-account', id: 'sg-account' });
    fillAccountArea(area);
    return area;
}

function fillAccountArea(area) {
    area.replaceChildren();
    if (!account) {
        area.append(h('a', { class: 'sg-btn sg-btn--ghost sg-account__login', href: loginHref() }, appIcon('user'), h('span', { i18n: 'nav.login' })));
        return;
    }
    area.append(
        h('button', { type: 'button', class: 'sg-account__toggle', 'data-i18n-aria': 'nav.accountMenu' }, avatar(account.name)),
        h('div', { class: 'sg-dropdown', 'uk-dropdown': 'mode: click; pos: bottom-right; offset: 12' },
            h('ul', { class: 'sg-menu' }, accountMenuItems())));
}

function menuDialog() {
    const dialog = h('dialog', { id: 'sg-offcanvas', class: 'sg-sheet sg-settings-sheet', 'aria-labelledby': 'sg-menu-title' },
        h('div', { class: 'sg-sheet__body sg-offcanvas' },
            h('span', { class: 'sg-sheet__grab', 'aria-hidden': 'true' }),
            h('div', { class: 'sg-sheet__head' },
                h('h2', { id: 'sg-menu-title', class: 'sg-sheet__title', i18n: 'shell.settings' }),
                h('button', { type: 'button', class: 'sg-icon-btn', 'data-menu-close': '', 'data-i18n-aria': 'common.close' }, appIcon('close'))),
            h('ul', { class: 'sg-menu' }, accountMenuItems()),
            h('div', { class: 'sg-preference' }, h('p', { class: 'sg-label', i18n: 'language.label' }), languageSwitch()),
            h('div', { class: 'sg-preference' }, h('p', { class: 'sg-label', i18n: 'layout.label' }), layoutSwitch())));
    dialog.addEventListener('click', event => {
        if (event.target === dialog || event.target.closest('[data-menu-close]')) dialog.close();
    });
    return dialog;
}

function header() {
    const menu = menuDialog();
    const menuButton = h('button', {
        type: 'button', class: 'sg-icon-btn sg-header__menu', 'data-i18n-aria': 'nav.openMenu',
        'aria-haspopup': 'dialog', 'aria-controls': 'sg-offcanvas'
    }, appIcon('settings'));
    menuButton.addEventListener('click', () => menu.showModal());
    return h('header', { class: 'sg-header' },
        h('div', { class: 'sg-container sg-header__inner' },
            logo(),
            h('nav', { class: 'sg-nav', 'data-i18n-aria': 'nav.main' }, navigation('sg-nav__link')),
            h('div', { class: 'sg-header__actions' },
                languageSwitch('sg-header__lang'),
                h('a', { class: 'sg-icon-btn sg-header__bell', href: '/notifications.html', 'data-i18n-aria': 'shell.notifications' }, appIcon('bell')),
                accountArea(), menuButton)),
        h('div', { class: 'sg-container sg-header__role' }, roleSwitch()),
        menu);
}

function footer() {
    return h('footer', { class: 'sg-footer' },
        h('div', { class: 'sg-container sg-footer__inner' },
            h('p', { class: 'sg-footer__copy', text: '© 2026 SaparGo' }),
            h('a', { href: '/profile.html#settings', class: 'sg-footer__settings', i18n: 'shell.settings' })));
}

async function loadAccount(translationsReady) {
    try {
        return await services.getAccount();
    } catch {
        await translationsReady;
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

export async function initPage({ active = 'home' } = {}) {
    activePage = normaliseActive(active);
    const translationsReady = initI18n();
    [account] = await Promise.all([loadAccount(translationsReady), translationsReady]);
    if (account?.language && account.language !== getLanguage()) await setLanguage(account.language);
    document.documentElement.dataset.role = getRole(account);
    const main = document.querySelector('main');
    if (main) {
        main.id ||= 'sg-main';
        main.setAttribute('tabindex', '-1');
        document.body.prepend(h('a', { class: 'sg-skip-link', href: `#${main.id}`, i18n: 'shell.skip' }));
    }
    document.getElementById('site-header')?.replaceWith(header());
    document.getElementById('site-footer')?.replaceWith(footer());
    document.body.append(bottomNav());
    translate(document);
    hydrateIcons();
    syncLanguageWithAccount();
    bindPreferences();
    document.body.classList.add('is-ready');
    return account;
}

function normaliseActive(active) {
    if (active.startsWith('create')) return 'create';
    if (['login', 'register', 'auth'].includes(active)) return 'profile';
    return active;
}

export function setActiveNavigation(active) {
    activePage = normaliseActive(active);
    document.querySelectorAll('[data-nav]').forEach(link => {
        const selected = link.dataset.nav === activePage;
        link.classList.toggle('is-active', selected);
        if (selected) link.setAttribute('aria-current', 'page');
        else link.removeAttribute('aria-current');
    });
}

export function getAccount() {
    return account;
}

export function setAccount(next) {
    account = next;
    const area = document.getElementById('sg-account');
    if (area) fillAccountArea(area);
    document.getElementById('sg-role')?.replaceWith(roleSwitch());
    const menu = document.getElementById('sg-offcanvas');
    menu?.querySelector('.sg-menu')?.replaceChildren(...accountMenuItems());
    syncRoleSwitch();
    translate(document);
}

export { loginHref };
