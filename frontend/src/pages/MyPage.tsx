import { useSearchParams } from 'react-router';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { Orders } from '../orders/Orders';

export default function MyPage() {
    const [params, setParams] = useSearchParams();
    const scope = params.get('scope') === 'history' ? 'history' : 'active';
    const publications = (params.get('tab') || params.get('section')) === 'publications';
    const { account, role, setRole } = useSession();
    const { t } = useLanguage();
    const change = (key: string, value: string) => {
        const next = new URLSearchParams(params);
        next.delete('section');
        next.set(key, value);
        setParams(next);
    };
    return (
        <div className="feed-app">
            <section className="sg-container my-page">
                <div className="page-heading">
                    <p className="page-heading__eyebrow">{t(`dashboard.context.${role}`)}</p>
                    <h1>{t('dashboard.ordersTitle')}</h1>
                </div>
                <div className="sg-segmented my-scope" role="group" aria-label={t('my.scopeLabel')}>
                    {['active', 'history'].map((value) => (
                        <button
                            className={`sg-segmented__option${scope === value ? ' is-active' : ''}`}
                            key={value}
                            aria-pressed={scope === value}
                            onClick={() => change('scope', value)}
                        >
                            {t(`my.scope.${value}`)}
                        </button>
                    ))}
                </div>
                <div className="my-section-tabs" role="group" aria-label={t('my.sections')}>
                    {['requests', 'publications'].map((value) => (
                        <button
                            className={`sg-link-btn${publications === (value === 'publications') ? ' is-active' : ''}`}
                            key={value}
                            aria-pressed={publications === (value === 'publications')}
                            onClick={() => change('tab', value)}
                        >
                            {t(value === 'requests' ? 'dashboard.ordersTitle' : 'my.tabs.publications')}
                        </button>
                    ))}
                </div>
                <Orders
                    key={`${account?.id}:${role}:${scope}:${publications}`}
                    scope={scope}
                    publications={publications}
                />
                {account?.vehicle && (
                    <button
                        className="sg-btn sg-btn--outline"
                        onClick={() => setRole(role === 'driver' ? 'client' : 'driver')}
                    >
                        {t(role === 'driver' ? 'dashboard.clientOrders' : 'dashboard.driverOrders')}
                    </button>
                )}
            </section>
        </div>
    );
}
