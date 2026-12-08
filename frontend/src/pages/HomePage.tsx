import { Link, useLocation } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { query, request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { PopularDirections } from '../components/PopularDirections';
import { Icon, State, today } from '../components/ui';
import { Orders, useOrders } from '../orders/Orders';
import { PublicationCard, endpoints, type Mode } from './SearchPage';
import type { Page, Publication } from '../types';
import { sectionLink } from '../navigation/sectionReturn';

export function isCurrentOffer(item: Publication, now = Date.now()) {
    if ('availableUntil' in item) return item.active && Date.parse(item.availableUntil) > now;
    if ('date' in item) return item.date >= today();
    return Date.parse(item.departureAt) > now;
}

function NearestOffer({ mode }: { mode: Mode }) {
    const { t } = useLanguage();
    const result = useQuery({
        queryKey: ['home-discover', mode],
        queryFn: async ({ signal }) => {
            let page = 0;
            while (true) {
                const result = await request<Page<Publication>>(
                    query(`/api/${endpoints[mode]}`, {
                        page,
                        size: 20,
                        mode: mode === 'passenger' || mode === 'parcel' ? mode : undefined,
                    }),
                    { signal },
                );
                const nearest = result.items.find((item) => isCurrentOffer(item));
                if (nearest) return nearest;
                if (!result.items.length || (page + 1) * result.size >= result.totalElements) return null;
                page++;
            }
        },
    });
    return (
        <section className="dashboard-discover">
            <div className="feed-home-section__head">
                <h3>{t(`dashboard.searchModes.${mode}`)}</h3>
                <Link className="sg-inline-action" to={`/?view=search&mode=${mode}`}>
                    {t('dashboard.viewAll')}
                    <Icon name="chevron-right" size={16} />
                </Link>
            </div>
            {result.isPending ? (
                <State />
            ) : result.isError ? (
                <State state="error" retry={() => void result.refetch()} />
            ) : result.data ? (
                <PublicationCard item={result.data} mode={mode} />
            ) : (
                <State state="empty" title="home.noOffers" />
            )}
        </section>
    );
}

const howSteps = [
    ['find', 'search'],
    ['agree', 'message'],
    ['contact', 'phone'],
    ['go', 'star'],
] as const;

export default function HomePage() {
    const { account, role } = useSession();
    const { t } = useLanguage();
    const location = useLocation();
    const driver = role === 'driver';
    const orders = useOrders('active', false, 0, 3);
    const modes: Mode[] = driver
        ? ['rides', 'parcelOrders', 'cargo', 'animals']
        : ['passenger', 'parcel', 'freeTransport'];
    const choices = [
        ['car', 'trip', `/?view=search&mode=${driver ? 'rides' : 'passenger'}`],
        [
            'package',
            'parcel',
            driver ? '/?view=search&mode=parcelOrders' : '/create.html?type=parcel&back=home',
        ],
        ['truck', 'cargo', driver ? '/?view=search&mode=cargo' : '/create.html?type=cargo&back=home'],
        ['paw', 'animals', driver ? '/animals.html?view=search' : '/create.html?type=animals&back=home'],
    ];
    return (
        <div className="feed-app">
            <section className="sg-container dashboard" id="home-sections">
                <div className="dashboard-intro">
                    <div className="dashboard-hero">
                        <p className="dashboard-hero__eyebrow">
                            {driver && account?.vehicle
                                ? `${account.vehicle.brand} ${account.vehicle.model}`
                                : t('dashboard.country')}
                        </p>
                        <h1>
                            {account
                                ? t('dashboard.greeting', { name: account.name.trim().split(/\s+/)[0] })
                                : t('dashboard.welcome')}
                        </h1>
                        <p className="dashboard-hero__lead">{t(`dashboard.lead.${role}`)}</p>
                    </div>
                    <section className="dashboard-services">
                        <h2>{t(driver ? 'dashboard.driverServicesTitle' : 'dashboard.servicesTitle')}</h2>
                        <div className="dashboard-services__grid">
                            {choices.map(([icon, key, to]) => (
                                <Link key={key} className="dashboard-service" to={to}>
                                    <span className="dashboard-service__icon">
                                        <Icon name={icon} size={26} />
                                    </span>
                                    <span>
                                        {t(`dashboard.${driver ? 'services' : 'clientActions'}.${key}`)}
                                    </span>
                                </Link>
                            ))}
                        </div>
                        <Link
                            className="dashboard-free-link"
                            to={
                                driver
                                    ? '/create.html?type=free-transport&back=home'
                                    : '/?view=search&mode=freeTransport'
                            }
                        >
                            <Icon name="truck" size={20} />
                            {t('freeTransport.title')}
                            <Icon name="chevron-right" size={16} />
                        </Link>
                    </section>
                </div>
                {account ? (
                    <section className="dashboard-orders">
                        <div className="feed-home-section__head">
                            <h2>{t('dashboard.ordersTitle')}</h2>
                            <Link className="dashboard-all" to={sectionLink('/?view=my', location)}>
                                {orders.data?.totalElements
                                    ? t('dashboard.allCount', { count: orders.data.totalElements })
                                    : t('dashboard.allOrders')}
                                <Icon name="chevron-right" size={16} />
                            </Link>
                        </div>
                        <Orders limit={3} />
                    </section>
                ) : (
                    <>
                        <PopularDirections />
                        <section className="dashboard-how sg-card" aria-labelledby="dashboard-how-title">
                            <h2 id="dashboard-how-title">{t('dashboard.howTitle')}</h2>
                            <p className="dashboard-how__lead">{t('dashboard.howLead')}</p>
                            <ol className="dashboard-how__steps">
                                {howSteps.map(([key, icon], index) => (
                                    <li className="dashboard-how__step" key={key}>
                                        <span className="dashboard-how__icon">
                                            <Icon name={icon} size={22} />
                                        </span>
                                        <div>
                                            <span className="dashboard-how__number">
                                                {t('dashboard.howStep', { number: index + 1 })}
                                            </span>
                                            <h3>{t(`dashboard.howSteps.${key}.title`)}</h3>
                                            <p>{t(`dashboard.howSteps.${key}.text`)}</p>
                                        </div>
                                    </li>
                                ))}
                            </ol>
                            <div className="dashboard-how__actions">
                                <Link className="sg-btn sg-btn--primary" to="/?view=search">
                                    <Icon name="search" size={18} />
                                    {t('dashboard.howFind')}
                                </Link>
                                <Link
                                    className="sg-btn sg-btn--outline"
                                    to="/create.html?type=trip&back=home"
                                >
                                    <Icon name="car" size={18} />
                                    {t('dashboard.howDriver')}
                                </Link>
                            </div>
                        </section>
                    </>
                )}
                {driver && (
                    <Link
                        className="sg-btn sg-btn--primary dashboard-create"
                        to="/create.html?type=trip&back=home"
                    >
                        {t('dashboard.createTrip')}
                        <Icon name="plus" size={20} />
                    </Link>
                )}
                <section className="dashboard-nearest">
                    <h2>{t(driver ? 'dashboard.driverDiscoverTitle' : 'dashboard.discoverTitle')}</h2>
                    <div className="dashboard-nearest__grid">
                        {modes.map((mode) => (
                            <NearestOffer key={mode} mode={mode} />
                        ))}
                    </div>
                </section>
                {account && <PopularDirections />}
            </section>
        </div>
    );
}
