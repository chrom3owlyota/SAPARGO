import { Link } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { query, request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { PopularDirections } from '../components/PopularDirections';
import { Icon, State } from '../components/ui';
import { Orders, useOrders } from '../orders/Orders';
import { PublicationCard } from './SearchPage';
import type { Page, Publication } from '../types';

export default function HomePage() {
    const { account, role } = useSession();
    const { t } = useLanguage();
    const driver = role === 'driver';
    const mode = driver ? 'rides' : 'passenger';
    const orders = useOrders();
    const discover = useQuery({
        queryKey: ['home-discover', mode],
        queryFn: ({ signal }) =>
            request<Page<Publication>>(
                query(`/api/${driver ? 'ride-requests' : 'trips'}`, {
                    page: 0,
                    size: 2,
                    mode: driver ? undefined : 'passenger',
                }),
                { signal },
            ),
    });
    const choices = driver
        ? [
              ['car', 'rides', '/?view=search&mode=rides'],
              ['package', 'parcels', '/?view=search&mode=parcelOrders'],
              ['truck', 'cargo', '/?view=search&mode=cargo'],
              ['paw', 'animals', '/animals.html?view=search'],
          ]
        : [
              ['car', 'trip', '/?view=search&mode=passenger'],
              ['package', 'parcel', '/?view=search&mode=parcel'],
              ['truck', 'cargo', '/?view=search&mode=freeTransport'],
              ['paw', 'animals', '/animals.html'],
          ];
    return (
        <div className="feed-app">
            <section className="sg-container dashboard" id="home-sections">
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
                                <span>{t(`dashboard.services.${key}`)}</span>
                            </Link>
                        ))}
                    </div>
                </section>
                <div className="dashboard-columns">
                    <section className="dashboard-orders">
                        <div className="feed-home-section__head">
                            <h2>{t('dashboard.ordersTitle')}</h2>
                            <Link className="dashboard-all" to="/?view=my">
                                {orders.data?.orders.length
                                    ? t('dashboard.allCount', { count: orders.data.orders.length })
                                    : t('dashboard.allOrders')}
                                <Icon name="chevron-right" size={16} />
                            </Link>
                        </div>
                        <Orders limit={3} />
                    </section>
                    <aside className="dashboard-aside">
                        {driver && (
                            <div id="home-driver-actions">
                                <Link
                                    className="dashboard-driver-action"
                                    to="/create.html?type=free-transport"
                                >
                                    <Icon name="truck" size={28} />
                                    <span>
                                        <strong>{t('freeTransport.publish')}</strong>
                                        <span className="sg-muted">{t('dashboard.freeTransportLead')}</span>
                                    </span>
                                    <Icon name="chevron-right" />
                                </Link>
                                <Link className="sg-btn sg-btn--primary" to="/create.html?type=trip">
                                    {t('dashboard.createTrip')}
                                    <Icon name="plus" size={20} />
                                </Link>
                            </div>
                        )}
                        <section className="dashboard-discover">
                            <div className="feed-home-section__head">
                                <h2>
                                    {t(driver ? 'dashboard.driverDiscoverTitle' : 'dashboard.discoverTitle')}
                                </h2>
                                <Link className="sg-inline-action" to={`/?view=search&mode=${mode}`}>
                                    {t('dashboard.viewAll')}
                                    <Icon name="chevron-right" size={16} />
                                </Link>
                            </div>
                            <div className="feed-grid">
                                {discover.isPending ? (
                                    <State />
                                ) : discover.isError ? (
                                    <State state="error" retry={() => void discover.refetch()} />
                                ) : !discover.data.items.length ? (
                                    <State state="empty" title="home.noOffers" />
                                ) : (
                                    discover.data.items.map((item) => (
                                        <PublicationCard key={item.id} item={item} mode={mode} />
                                    ))
                                )}
                            </div>
                        </section>
                    </aside>
                </div>
                <PopularDirections />
            </section>
        </div>
    );
}
