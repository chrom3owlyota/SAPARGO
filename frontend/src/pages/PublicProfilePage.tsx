import { useEffect } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router';
import { useInfiniteQuery, useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { FreeTransport, Page, PublicProfile } from '../types';
import { Avatar, DateTime, isNotFound, NotFound, State } from '../components/ui';
import { CatalogLabel } from '../components/Catalog';
import { BackLink } from '../components/Back';
import { ReviewList } from '../components/Reviews';
import { FreeTransportCard } from '../free-transport/components';
import { publicProfileBackLink } from '../navigation/profileReturn';

export default function PublicProfilePage() {
    const [params] = useSearchParams();
    const location = useLocation();
    const id = params.get('id') || '';
    const { account } = useSession();
    const { t } = useLanguage();
    const own = account?.id === id;
    const back = publicProfileBackLink(params, location.state, own);
    const backLink = (
        <BackLink
            className="sg-inline-action public-profile__back"
            to={back.to}
            label={t(back.label)}
            desktopArrowSize={24}
            replace
        />
    );
    const profile = useQuery({
        queryKey: ['public-profile', id],
        enabled: !!id,
        queryFn: ({ signal }) => request<PublicProfile>(`/api/users/${encodeURIComponent(id)}`, { signal }),
    });
    const title = `${profile.data?.name ?? t('pageTitles.publicProfile')} · SaparGo`;
    useEffect(() => {
        document.title = title;
    }, [title]);
    if (!id || profile.isPending || profile.isError)
        return (
            <div className="sg-page">
                <div className="sg-container public-profile">
                    {backLink}
                    {!id || isNotFound(profile.error) ? (
                        <NotFound title="publicProfile.notFoundTitle" text="publicProfile.notFoundText" />
                    ) : profile.isPending ? (
                        <State />
                    ) : (
                        <State state="error" retry={() => void profile.refetch()} />
                    )}
                </div>
            </div>
        );
    const user = profile.data;
    return (
        <div className="sg-page">
            <div className="sg-container public-profile">
                {backLink}
                <article className="sg-card sg-card--pad public-profile__card">
                    <div className="profile__head">
                        <Avatar name={user.name} userId={user.id} />
                        <div className="profile__title">
                            <h1>{user.name}</h1>
                            <p className="sg-muted">
                                {t('publicProfile.since')} <DateTime value={user.registeredAt} numeric />
                            </p>
                        </div>
                        {own && (
                            <Link className="sg-btn sg-btn--outline" to="/profile.html">
                                {t('publicProfile.edit')}
                            </Link>
                        )}
                    </div>
                    <p className="sg-muted">
                        {user.vehicle ? (
                            <>
                                <CatalogLabel kind="VEHICLE_TYPE" code={user.vehicle.type} /> ·{' '}
                                {user.vehicle.brand}
                            </>
                        ) : (
                            t('publicProfile.noVehicle')
                        )}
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
