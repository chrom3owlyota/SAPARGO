import { cargoVehicle } from '../components/Catalog';
import { useQuery } from '@tanstack/react-query';
import { query, request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { State, today } from '../components/ui';
import { Panel } from './actions';
import { PublicationCard } from '../pages/SearchPage';
import type { Cargo, Page, Parcel, Place, Ride, Trip } from '../types';

export function RouteMatches({ trip }: { trip: Trip }) {
    const { t } = useLanguage();
    const result = useQuery({
        queryKey: ['route-matches', trip.id],
        enabled: trip.acceptingRequests,
        queryFn: ({ signal }) =>
            request<{ rideRequests: Ride[]; parcelOrders: Parcel[]; cargoRequests: Cargo[] }>(
                `/api/trips/${trip.id}/matches`,
                { signal },
            ),
    });
    if (!trip.acceptingRequests) return null;
    return (
        <Panel title="routeMatches.title">
            <p className="details-hint">{t('routeMatches.hint')}</p>
            {result.isPending ? (
                <State />
            ) : result.isError ? (
                <State state="error" retry={() => void result.refetch()} />
            ) : (
                <div className="route-matches__body">
                    {(['rideRequests', 'parcelOrders', 'cargoRequests'] as const).map((key, index) => (
                        <section className="route-matches__group" key={key}>
                            <h3 className="route-matches__title">
                                {t(`routeMatches.${['rides', 'parcels', 'cargo'][index]}`)}{' '}
                                <span className="route-matches__count">{result.data[key].length}</span>
                            </h3>
                            {result.data[key].length ? (
                                result.data[key].map((item) => (
                                    <PublicationCard
                                        key={item.id}
                                        item={item}
                                        mode={(['rides', 'parcelOrders', 'cargo'] as const)[index]}
                                    />
                                ))
                            ) : (
                                <p className="details-hint">
                                    {t(`routeMatches.${['emptyRides', 'emptyParcels', 'emptyCargo'][index]}`)}
                                </p>
                            )}
                        </section>
                    ))}
                </div>
            )}
        </Panel>
    );
}
export function ReturnOrders({ from, to }: { from: Place; to: Place }) {
    const { account } = useSession();
    const { t } = useLanguage();
    const result = useQuery({
        queryKey: ['return-orders', account?.id, from.localityKey, to.localityKey, account?.vehicle?.type],
        enabled: !!account?.vehicle,
        queryFn: async ({ signal }) => {
            const params = { fromLocalityKey: to.localityKey, page: 0, size: 50 };
            const [rides, parcels, cargo] = await Promise.all([
                request<Page<Ride>>(query('/api/ride-requests', params), { signal }),
                request<Page<Parcel>>(query('/api/parcel-orders', params), { signal }),
                cargoVehicle(account!.vehicle!.type)
                    ? request<Page<Cargo>>(
                          query('/api/cargo-requests', { ...params, vehicleType: account!.vehicle!.type }),
                          { signal },
                      )
                    : Promise.resolve({ items: [] as Cargo[] }),
            ]);
            const items = [
                ...rides.items.map((item) => ({
                    item,
                    mode: 'rides' as const,
                    owner: item.passenger.id,
                    date: item.departureAt,
                })),
                ...parcels.items.map((item) => ({
                    item,
                    mode: 'parcelOrders' as const,
                    owner: item.sender.id,
                    date: item.date,
                })),
                ...cargo.items.map((item) => ({
                    item,
                    mode: 'cargo' as const,
                    owner: item.client.id,
                    date: item.departureAt,
                })),
            ];
            const lastDay = new Date(Date.parse(`${today()}T00:00:00Z`) + 2 * 86400000)
                .toISOString()
                .slice(0, 10);
            return items
                .filter(
                    (entry) =>
                        entry.owner !== account!.id &&
                        entry.date.slice(0, 10) >= today() &&
                        entry.date.slice(0, 10) <= lastDay,
                )
                .sort(
                    (a, b) =>
                        Number(b.item.to.localityKey === from.localityKey) -
                            Number(a.item.to.localityKey === from.localityKey) ||
                        a.date.localeCompare(b.date),
                );
        },
    });
    if (!account?.vehicle) return null;
    return (
        <Panel title="returnTrip.title">
            <p className="sg-muted">
                {t('returnTrip.lead', { place: to.localityName || to.label, days: 3 })}
            </p>
            {result.isPending ? (
                <State />
            ) : result.isError ? (
                <State state="error" title="returnTrip.errorTitle" retry={() => void result.refetch()} />
            ) : result.data.length ? (
                result.data.map((entry) => (
                    <PublicationCard key={entry.item.id} item={entry.item} mode={entry.mode} />
                ))
            ) : (
                <State state="empty" title="returnTrip.emptyTitle" text="returnTrip.emptyText" />
            )}
        </Panel>
    );
}
