import { BalanceNotice } from '../balance/BalanceNotice';
import { useEffect, useRef, useState, type ReactNode } from 'react';
import { Link, useLocation, useNavigate } from 'react-router';
import { useLanguage } from '../i18n';
import { useLayout } from '../layout';
import { useSession } from '../session';
import { Action, Avatar, DateTime, Icon, Modal } from './ui';
import { NotificationCount } from './NotificationCount';
import { ChatCount } from '../chat/ChatCount';
import { PageScrolling } from './PageScrolling';

const links = [
    { key: 'home', to: '/', icon: 'home' },
    { key: 'search', to: '/?view=search', icon: 'search' },
    { key: 'create', to: '/create.html', icon: 'plus' },
    { key: 'my', to: '/?view=my', icon: 'inbox' },
    { key: 'profile', to: '/profile.html', icon: 'user' },
];
export function LanguageSwitch({ className = '' }: { className?: string }) {
    const { language, t } = useLanguage();
    const { saveLanguage, savingLanguage } = useSession();
    const [failed, setFailed] = useState(false);
    async function choose(next: 'ru' | 'ky') {
        try {
            await saveLanguage(next);
            setFailed(false);
        } catch {
            setFailed(true);
        }
    }
    return (
        <>
            <div className={`sg-lang ${className}`} role="group" aria-label={t('language.label')}>
                {(['ru', 'ky'] as const).map((value) => (
                    <button
                        key={value}
                        type="button"
                        data-language={value}
                        disabled={savingLanguage}
                        className={`sg-lang__option${language === value ? ' is-active' : ''}`}
                        aria-pressed={language === value}
                        onClick={() => void choose(value)}
                    >
                        {value === 'ru' ? 'РУС' : 'КЫР'}
                    </button>
                ))}
            </div>
            {failed && (
                <button className="sg-link-btn" onClick={() => void choose(language)}>
                    {t('accountState.languageNotSaved')} {t('states.retry')}
                </button>
            )}
        </>
    );
}

export function LayoutSwitch() {
    const { choice, setChoice } = useLayout();
    const { t } = useLanguage();
    return (
        <div className="sg-segmented sg-layout-switch" role="group" aria-label={t('layout.label')}>
            {(['auto', 'mobile', 'desktop'] as const).map((value) => (
                <button
                    key={value}
                    type="button"
                    className={`sg-segmented__option${value === choice ? ' is-active' : ''}`}
                    data-layout-choice={value}
                    aria-pressed={value === choice}
                    onClick={() => setChoice(value)}
                >
                    {t(`layout.${value}`)}
                </button>
            ))}
        </div>
    );
}

export function Shell({ children }: { children: ReactNode }) {
    const { account, pending, error, role, setRole, logout } = useSession();
    const { t } = useLanguage();
    const location = useLocation();
    const navigate = useNavigate();
    const [menu, setMenu] = useState(false);
    const [accountMenu, setAccountMenu] = useState(false);
    const accountRef = useRef<HTMLDivElement>(null);
    const accountToggle = useRef<HTMLButtonElement>(null);
    const keyboardOpen = useRef(false);
    const params = new URLSearchParams(location.search);
    const active = location.pathname.includes('create')
        ? 'create'
        : /profile|login|register|auth/.test(location.pathname)
          ? 'profile'
          : location.pathname === '/'
            ? params.get('view') || 'home'
            : '';
    useEffect(() => {
        setMenu(false);
        setAccountMenu(false);
        document.documentElement.dataset.view = active;
    }, [location.key]);
    useEffect(() => {
        if (!accountMenu) return;
        const container = accountRef.current;
        if (keyboardOpen.current)
            container?.querySelector<HTMLElement>('.sg-dropdown a, .sg-dropdown button')?.focus();
        const outside = (event: PointerEvent) => {
            if (container && !container.contains(event.target as Node)) setAccountMenu(false);
        };
        const key = (event: KeyboardEvent) => {
            if (event.key !== 'Escape') return;
            setAccountMenu(false);
            accountToggle.current?.focus();
        };
        const focus = (event: FocusEvent) => {
            if (container && event.target instanceof Node && !container.contains(event.target))
                setAccountMenu(false);
        };
        document.addEventListener('pointerdown', outside);
        document.addEventListener('keydown', key);
        document.addEventListener('focusin', focus);
        return () => {
            document.removeEventListener('pointerdown', outside);
            document.removeEventListener('keydown', key);
            document.removeEventListener('focusin', focus);
        };
    }, [accountMenu]);
    const navigation = (className: string) =>
        links.map((link) => (
            <Link
                key={link.key}
                data-nav={link.key}
                className={`${className}${active === link.key ? ' is-active' : ''}`}
                aria-current={active === link.key ? 'page' : undefined}
                to={link.to}
            >
                <Icon name={link.icon} />
                <span>{t(`nav.${link.key}`)}</span>
            </Link>
        ));
    const loginUrl = `/login.html?${new URLSearchParams({ next: location.pathname + location.search + location.hash })}`;
    const accountLinks = (
        <ul className="sg-menu">
            {account ? (
                <>
                    <li className="sg-menu__identity">
                        <strong>{account.name}</strong>
                        <span className="sg-muted">
                            {t('fields.email')}: {account.email}
                        </span>
                    </li>
                    <li>
                        <Link to="/profile.html">
                            <Icon name="user" />
                            {t('nav.profile')}
                        </Link>
                    </li>
                    <li>
                        <Link to="/?view=my">
                            <Icon name="inbox" />
                            {t('nav.my')}
                        </Link>
                    </li>
                    <li>
                        <Link to="/messages.html">
                            <Icon name="message" />
                            {t('chat.title')}
                        </Link>
                    </li>
                    {!account.vehicle && (
                        <li>
                            <Link to="/profile.html#vehicle">
                                <Icon name="car" />
                                {t('shell.becomeDriver')}
                            </Link>
                        </li>
                    )}
                    <li>
                        <Action
                            label="nav.logout"
                            variant="ghost"
                            action={async () => {
                                await logout();
                                navigate('/');
                            }}
                        />
                    </li>
                </>
            ) : (
                !pending &&
                !error && (
                    <li>
                        <Link to={loginUrl}>{t('nav.login')}</Link>
                    </li>
                )
            )}
        </ul>
    );
    return (
        <>
            <PageScrolling />
            <a className="sg-skip-link" href="#sg-main">
                {t('shell.skip')}
            </a>
            <header className="sg-header">
                <div className="sg-container sg-header__inner">
                    <Link className="sg-logo" to="/">
                        <span className="sg-logo__text">SaparGo</span>
                    </Link>
                    <nav className="sg-nav" aria-label={t('nav.main')}>
                        {navigation('sg-nav__link')}
                    </nav>
                    <div className="sg-header__actions">
                        <LanguageSwitch className="sg-header__lang" />
                        {account && (
                            <Link
                                className="sg-icon-btn sg-header__bell sg-header__chat"
                                to="/messages.html"
                                aria-label={t('chat.title')}
                            >
                                <Icon name="message" />
                                <ChatCount />
                            </Link>
                        )}
                        <Link
                            className="sg-icon-btn sg-header__bell"
                            to="/notifications.html"
                            aria-label={t('shell.notifications')}
                        >
                            <Icon name="bell" />
                            <NotificationCount />
                        </Link>
                        <div className="sg-account" id="sg-account" ref={accountRef}>
                            {account ? (
                                <>
                                    <button
                                        ref={accountToggle}
                                        type="button"
                                        className="sg-account__toggle"
                                        aria-label={t('nav.accountMenu')}
                                        aria-expanded={accountMenu}
                                        aria-controls="sg-account-menu"
                                        aria-haspopup="true"
                                        onClick={(event) => {
                                            keyboardOpen.current = event.detail === 0;
                                            setAccountMenu(!accountMenu);
                                        }}
                                    >
                                        <Avatar name={account.name} userId={account.id} />
                                    </button>
                                    {accountMenu && (
                                        <div className="sg-dropdown sg-dropdown--react" id="sg-account-menu">
                                            {accountLinks}
                                        </div>
                                    )}
                                </>
                            ) : (
                                !pending &&
                                !error && (
                                    <Link className="sg-btn sg-btn--ghost sg-account__login" to={loginUrl}>
                                        <Icon name="user" />
                                        {t('nav.login')}
                                    </Link>
                                )
                            )}
                        </div>
                        <button
                            className="sg-icon-btn sg-header__menu"
                            aria-label={t('nav.openMenu')}
                            aria-haspopup="dialog"
                            onClick={() => setMenu(true)}
                        >
                            <Icon name="settings" />
                        </button>
                    </div>
                </div>
                {account?.vehicle && active !== 'my' && (
                    <div className="sg-container sg-header__role">
                        <div className="sg-role" id="sg-role">
                            <div
                                className="sg-segmented sg-role__options"
                                role="group"
                                aria-label={t('shell.role')}
                            >
                                {(['client', 'driver'] as const).map((value) => (
                                    <button
                                        type="button"
                                        key={value}
                                        className={`sg-segmented__option${value === role ? ' is-active' : ''}`}
                                        data-role-choice={value}
                                        aria-pressed={value === role}
                                        onClick={() => setRole(value)}
                                    >
                                        {t(`shell.${value}`)}
                                    </button>
                                ))}
                            </div>
                        </div>
                    </div>
                )}
            </header>
            <main id="sg-main" tabIndex={-1}>
                {account?.restriction && (
                    <aside className="sg-container restriction-banner" role="status">
                        <strong>{t(`moderation.types.${account.restriction.type}`)}</strong>
                        <p>{account.restriction.reason}</p>
                        <p>
                            {account.restriction.endsAt ? (
                                <DateTime value={account.restriction.endsAt} />
                            ) : (
                                t('moderation.permanent')
                            )}
                        </p>
                    </aside>
                )}
                <BalanceNotice />
                {children}
            </main>
            <footer className="sg-footer">
                <div className="sg-container sg-footer__inner">
                    <p className="sg-footer__copy">© 2026 SaparGo</p>
                </div>
            </footer>
            <div className="sg-bottom">
                <nav className="sg-bottom-nav" aria-label={t('nav.main')}>
                    {navigation('sg-bottom-nav__link')}
                </nav>
            </div>
            {menu && (
                <Modal title="shell.settings" onClose={() => setMenu(false)}>
                    {accountLinks}
                    <p className="sg-label">{t('language.label')}</p>
                    <LanguageSwitch />
                    <p className="sg-label">{t('layout.label')}</p>
                    <LayoutSwitch />
                </Modal>
            )}
        </>
    );
}