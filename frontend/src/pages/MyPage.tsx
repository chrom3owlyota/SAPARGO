import { useEffect, useRef } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { Orders, useOrders } from '../orders/Orders';
import { listPage } from '../navigation/publicationReturn';
import { Icon } from '../components/ui';
import { SectionTitle } from '../components/SectionTitle';
import { sectionLink } from '../navigation/sectionReturn';

export default function MyPage() {
    const [params, setParams] = useSearchParams();
    const location = useLocation();
    const scope = params.get('scope') === 'history' ? 'history' : 'active';
    const publications = (params.get('tab') || params.get('section')) === 'publications';
    const { account, role, isAdmin, setRole } = useSession();
    const { t } = useLanguage();
    const orders = useOrders(scope, publications, listPage(params.get('page')));
    const heading = useRef<HTMLDivElement>(null);
    const shownRole = useRef(role);
    const scrollPending = useRef(false);
    useEffect(() => {
        if (shownRole.current === role) return;
        shownRole.current = role;
        scrollPending.current = true;
        if (params.has('page'))
            setParams(
                (current) => {
                    const next = new URLSearchParams(current);
                    next.delete('page');
                    return next;
                },
                { replace: true },
            );
    }, [role, params, setParams]);
    useEffect(() => {
        if (!scrollPending.current || orders.isPending || params.has('page')) return;
        scrollPending.current = false;
        heading.current?.scrollIntoView({ block: 'start' });
    }, [role, orders.isPending, params]);
    const title = publications ? 'my.tabs.publications' : 'dashboard.ordersTitle';
    const scopeLink = new URLSearchParams(params);
    scopeLink.set('view', 'my');
    scopeLink.set('scope', scope === 'history' ? 'active' : 'history');
    scopeLink.delete('page');
    const change = (key: string, value: string) => {
        const next = new URLSearchParams(params);
        next.delete('section');
        next.delete('page');
        next.set(key, value);
        setParams(next);
    };
    return (
        <div className="feed-app">
            <section className="sg-container my-page">
                <div className="page-heading" ref={heading}>
                    <p className="page-heading__eyebrow">{t(`dashboard.context.${role}`)}</p>
                    <SectionTitle fallback="/">
                        {scope === 'history' ? t('my.archiveTitle', { section: t(title) }) : t(title)}
                    </SectionTitle>
                </div>
                <div className="sg-segmented my-section-tabs" role="group" aria-label={t('my.sections')}>
                    {['requests', 'publications'].map((value) => (
                        <button
                            type="button"
                            className={`sg-segmented__option${publications === (value === 'publications') ? ' is-active' : ''}`}
                            key={value}
                            aria-pressed={publications === (value === 'publications')}
                            onClick={() => change('tab', value)}
                        >
                            {t(value === 'requests' ? 'my.ordersLabel' : 'my.publicationsLabel')}
                        </button>
                    ))}
                </div>
                <div className="my-list-heading">
                    <p className="sg-muted">
                        {t(
                            scope === 'history'
                                ? 'my.archiveHint'
                                : publications
                                  ? 'my.publicationsHint'
                                  : 'my.ordersHint',
                        )}
                    </p>
                    <Link className="sg-inline-action" to={`/?${scopeLink}`}>
                        <Icon name={scope === 'history' ? 'arrow-left' : 'history'} size={18} />
                        {t(scope === 'history' ? 'my.toCurrent' : 'my.archive')}
                    </Link>
                </div>
                {account && !publications && (
                    <div className="my-secondary-actions">
                        <Link className="sg-inline-action" to={sectionLink('/complaints.html', location)}>
                            {t('complaints.mine')}
                        </Link>
                    </div>
                )}
                <Orders
                    key={`${account?.id}:${role}:${scope}:${publications}`}
                    scope={scope}
                    publications={publications}
                />
                {!isAdmin && account?.vehicle && (
                    <button
                        type="button"
                        className="sg-btn sg-btn--outline my-role-action"
                        onClick={() => setRole(role === 'driver' ? 'client' : 'driver')}
                    >
                        {t(role === 'driver' ? 'dashboard.clientOrders' : 'dashboard.driverOrders')}
                    </button>
                )}
            </section>
        </div>
    );
}
