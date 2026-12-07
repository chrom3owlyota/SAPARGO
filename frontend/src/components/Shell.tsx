import { BalanceNotice } from '../balance/BalanceNotice';
import { useEffect, useState, type ReactNode } from 'react';
import { Link, useLocation, useNavigate } from 'react-router';
import { languages, useLanguage } from '../i18n';
import type { Language } from '../types';
import { useLayout } from '../layout';
import { useSession } from '../session';
import { Action, Avatar, DateTime, Icon, Modal } from './ui';
import { NotificationCount } from './NotificationCount';
import { ChatCount } from '../chat/ChatCount';
import { messagesUrl } from '../chat/chat';
import { notificationsLink } from '../navigation/notificationsReturn';
import { PageScrolling } from './PageScrolling';
import { useRememberCreationOrigin } from '../navigation/creationReturn';
import logo from '../assets/SaparGo-logo-v5.png';
import icon from '../assets/SaparGo-icon-v5.png';

const links = [
    { key: 'home', to: '/', icon: 'home' },
    { key: 'search', to: '/?view=search', icon: 'search' },
    { key: 'create', to: '/create.html', icon: 'plus' },
    { key: 'my', to: '/?view=my', icon: 'inbox' },
    { key: 'profile', to: '/profile.html', icon: 'user' },
];
const languageCodes: Record<Language, string> = { ru: 'РУС', ky: 'КЫР', en: 'ENG' };
export function LanguageSwitch({ className = '' }: { className?: string }) {
    const { language, t } = useLanguage();
    const { saveLanguage, savingLanguage } = useSession();
    const [failed, setFailed] = useState(false);
    async function choose(next: Language) {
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
                {languages.map((value) => (
                    <button
                        key={value}
                        type="button"
                        data-language={value}
                        disabled={savingLanguage}
                        className={`sg-lang__option${language === value ? ' is-active' : ''}`}
                        aria-pressed={language === value}
                        onClick={() => void choose(value)}
                    >
                        {languageCodes[value]}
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

export function RoleSwitch() {
    const { role, setRole } = useSession();
    const { t } = useLanguage();
    return (
        <>
            <div className="sg-segmented sg-role-switch" role="group" aria-label={t('shell.role')}>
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
            <p className="sg-hint sg-role-switch__hint">{t('shell.roleHint')}</p>
        </>
    );
}

export function Shell({ children }: { children: ReactNode }) {
    useRememberCreationOrigin();
    const { account, pending, error, isAdmin, logout } = useSession();
    const { t } = useLanguage();
    const location = useLocation();
    const navigate = useNavigate();
    const messagesLink = messagesUrl(location.pathname + location.search + location.hash);
    const [menu, setMenu] = useState(false);
    const params = new URLSearchParams(location.search);
    const creating = location.pathname === '/create.html';
    const active =
        location.pathname === '/admin.html'
            ? 'admin'
            : location.pathname.includes('create')
              ? 'create'
              : /profile|login|register|auth/.test(location.pathname)
                ? 'profile'
                : location.pathname === '/'
                  ? params.get('view') || 'home'
                  : '';
    useEffect(() => {
        setMenu(false);
        document.documentElement.dataset.view = active;
    }, [location.key]);
    const topLinks = isAdmin
        ? [{ key: 'admin', to: '/admin.html', icon: 'shield' }]
        : links.filter((link) => link.key !== 'profile');
    const navigation = (className: string, items = links) =>
        items.map((link) => (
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
    const loginUrl = '/login.html';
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
                        <Link to="/?view=my">
                            <Icon name="inbox" />
                            {t('nav.my')}
                        </Link>
                    </li>
                    <li>
                        <Link to={messagesLink}>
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
            <header className={`sg-header${creating ? ' sg-header--creating' : ''}`}>
                <div className="sg-container sg-header__inner">
                    <Link className="sg-logo" to={isAdmin ? '/admin.html' : '/'}>
                        <picture>
                            <source media="(max-width: 540px)" srcSet={icon} width={1024} height={1024} />
                            <img
                                className="sg-logo__image"
                                src={logo}
                                width={1960}
                                height={520}
                                alt="SaparGo"
                            />
                        </picture>
                    </Link>
                    {active === 'admin' && isAdmin ? (
                        <span className="sg-admin-heading">{t('profileUi.admin')}</span>
                    ) : (
                        <nav
                            className={`sg-nav${isAdmin ? ' sg-nav--admin' : ''}`}
                            aria-label={t('nav.main')}
                        >
                            {navigation('sg-nav__link', topLinks)}
                        </nav>
                    )}
                    <div className="sg-header__actions">
                        {!isAdmin && (
                            <>
                                <LanguageSwitch className="sg-header__lang" />
                                {account && (
                                    <Link
                                        className="sg-icon-btn sg-header__bell sg-header__chat"
                                        to={messagesLink}
                                        aria-label={t('chat.title')}
                                    >
                                        <Icon name="message" />
                                        <ChatCount />
                                    </Link>
                                )}
                                <Link
                                    className="sg-icon-btn sg-header__bell"
                                    {...notificationsLink(location)}
                                    aria-label={t('shell.notifications')}
                                >
                                    <Icon name="bell" />
                                    <NotificationCount />
                                </Link>
                            </>
                        )}
                        <div
                            className={`sg-account${account ? ' sg-account--authenticated' : ''}`}
                            id="sg-account"
                        >
                            {account ? (
                                <Link
                                    to="/profile.html"
                                    className="sg-account__profile"
                                    aria-label={t('nav.profile')}
                                    title={t('nav.profile')}
                                >
                                    <Avatar name={account.name} userId={account.id} />
                                </Link>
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
                        {isAdmin ? (
                            <Link
                                className="sg-icon-btn sg-header__menu"
                                to="/profile.html#settings"
                                aria-label={t('shell.settings')}
                            >
                                <Icon name="gear" />
                            </Link>
                        ) : (
                            <button
                                className="sg-icon-btn sg-header__menu"
                                aria-label={t('nav.openMenu')}
                                aria-haspopup="dialog"
                                onClick={() => setMenu(true)}
                            >
                                <Icon name="gear" />
                            </button>
                        )}
                    </div>
                </div>
                {isAdmin && active !== 'admin' && (
                    <div className="sg-container sg-header__admin-mobile">
                        <Link
                            className="sg-nav__link"
                            to="/admin.html"
                            aria-current={active === 'admin' ? 'page' : undefined}
                        >
                            <Icon name="shield" />
                            {t('nav.admin')}
                        </Link>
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
                {!isAdmin && <BalanceNotice />}
                {children}
            </main>
            {!isAdmin && active === 'home' && (
                <footer className={`sg-footer${creating ? ' sg-footer--creating' : ''}`}>
                    <div className="sg-container sg-footer__inner">
                        <p className="sg-footer__copy">© 2026 SaparGo</p>
                    </div>
                </footer>
            )}
            {!isAdmin && (
                <div className={`sg-bottom${creating ? ' sg-bottom--creating' : ''}`}>
                    <nav className="sg-bottom-nav" aria-label={t('nav.main')}>
                        {navigation('sg-bottom-nav__link')}
                    </nav>
                </div>
            )}
            {menu && !isAdmin && (
                <Modal title="shell.settings" onClose={() => setMenu(false)}>
                    {accountLinks}
                    {account?.vehicle && (
                        <>
                            <p className="sg-label">{t('shell.role')}</p>
                            <RoleSwitch />
                        </>
                    )}
                    <p className="sg-label">{t('language.label')}</p>
                    <LanguageSwitch />
                    <p className="sg-label">{t('layout.label')}</p>
                    <LayoutSwitch />
                </Modal>
            )}
        </>
    );
}
