import { useEffect } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useInfiniteQuery, useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { FreeTransport, Page, PublicProfile } from '../types';
import { Avatar, DateTime, Icon, isNotFound, NotFound, State } from '../components/ui';
import { ReviewList } from '../components/Reviews';
import { FreeTransportCard } from '../free-transport/components';

export default function PublicProfilePage() {
    const [params] = useSearchParams();
    const id = params.get('id') || '';
    const { account } = useSession();
    const { t } = useLanguage();
    const profile = useQuery({
        queryKey: ['public-profile', id],
        enabled: !!id,
        queryFn: ({ signal }) => request<PublicProfile>(`/api/users/${encodeURIComponent(id)}`, { signal }),
    });
    useEffect(() => {
        if (profile.data) document.title = `${profile.data.name} · SaparGo`;
    }, [profile.data]);
    if (!id || isNotFound(profile.error))
        return <NotFound title="publicProfile.notFoundTitle" text="publicProfile.notFoundText" />;
    if (profile.isPending) return <State />;
    if (profile.isError) return <State state="error" retry={() => void profile.refetch()} />;
    const user = profile.data;
    return (
        <div className="sg-page">
            <div className="sg-container public-profile">
                <Link
                    className="sg-inline-action"
                    to={account?.id === id ? '/profile.html' : '/?view=search'}
                >
                    <Icon name="arrow-left" />
                    {t(account?.id === id ? 'nav.profile' : 'nav.search')}
                </Link>
                <article className="sg-card sg-card--pad public-profile__card">
                    <div className="profile__head">
                        <Avatar name={user.name} userId={user.id} />
                        <div className="profile__title">
                            <h1>{user.name}</h1>
                            <p className="sg-muted">
                                {t('publicProfile.since')} <DateTime value={user.registeredAt} numeric />
                            </p>
                        </div>
                        {account?.id === id && (
                            <Link className="sg-btn sg-btn--outline" to="/profile.html">
                                {t('publicProfile.edit')}
                            </Link>
                        )}
                    </div>
                    <p className="sg-muted">
                        {user.vehicle
                            ? `${t(`vehicleType.${user.vehicle.type}`)} · ${user.vehicle.brand}`
                            : t('publicProfile.noVehicle')}
                    </p>
                    <div className="public-profile__stats">
                        {[
                            [user.completedTransports, 'completed'],
                            [user.rating ?? t('reviews.noRatings'), 'rating'],
                            [user.reviewsCount, 'reviewsCount'],
                        ].map(([value, label]) => (
                            <div className="public-profile__stat" key={label}>
                                <strong>{value}</strong>
                                <span>{t(`publicProfile.${label}`)}</span>
                            </div>
                        ))}
                    </div>
                </article>
                {user.vehicle && <UserTransports id={id} />}
                <section className="sg-card sg-card--pad public-profile__reviews" id="reviews">
                    <h2>{t('publicProfile.reviewsTitle')}</h2>
                    <ReviewList userId={id} />
                </section>
            </div>
        </div>
    );
}
function UserTransports({ id }: { id: string }) {
    const { t } = useLanguage();
    const result = useInfiniteQuery({
        queryKey: ['user-transports', id],
        initialPageParam: 0,
        queryFn: ({ signal, pageParam }) =>
            request<Page<FreeTransport>>(`/api/users/${id}/free-transports?page=${pageParam}&size=6`, {
                signal,
            }),
        getNextPageParam: (page) =>
            (page.page + 1) * page.size < page.totalElements ? page.page + 1 : undefined,
    });
    return (
        <section className="public-profile__transports">
            <h2>{t('freeTransport.title')}</h2>
            {result.isPending ? (
                <State />
            ) : result.isError ? (
                <State state="error" retry={() => void result.refetch()} />
            ) : (
                <>
                    <div className="feed-grid">
                        {result.data.pages
                            .flatMap((page) => page.items)
                            .map((item) => (
                                <FreeTransportCard key={item.id} item={item} />
                            ))}
                    </div>
                    {result.hasNextPage && (
                        <button
                            className="sg-btn sg-btn--outline"
                            disabled={result.isFetchingNextPage}
                            onClick={() => void result.fetchNextPage()}
                        >
                            {t('feed.loadMore')}
                        </button>
                    )}
                </>
            )}
        </section>
    );
}
