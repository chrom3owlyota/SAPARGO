import { Link } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { query, request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { Icon, State } from './ui';

export function PopularDirections() {
    const { t } = useLanguage();
    const { role } = useSession();
    const mode = role === 'driver' ? 'rides' : 'passenger';
    const result = useQuery({
        queryKey: ['directions', role],
        queryFn: ({ signal }) =>
            request<{
                items: {
                    from: { localityKey: string; localityName: string };
                    to: { localityKey: string; localityName: string };
                    publicationCount: number;
                }[];
            }>(query('/api/directions/popular', { role }), { signal }),
    });
    return (
        <section className="feed-home-section dashboard-directions">
            <h2>{t('home.popularTitle')}</h2>
            <div className="feed-directions">
                {result.isPending ? (
                    <State />
                ) : result.isError ? (
                    <State state="error" retry={() => void result.refetch()} />
                ) : !result.data.items.length ? (
                    <State state="empty" title="home.noOffers" />
                ) : (
                    result.data.items.map((item) => (
                        <Link
                            className="feed-direction-card"
                            key={`${item.from.localityKey}:${item.to.localityKey}`}
                            to={`/?${new URLSearchParams({ view: 'search', mode, fromKey: item.from.localityKey, fromName: item.from.localityName, toKey: item.to.localityKey, toName: item.to.localityName })}`}
                        >
                            <span className="feed-direction-card__route">
                                <span>{item.from.localityName}</span>
                                <Icon name="arrow-right" size={18} />
                                <span>{item.to.localityName}</span>
                            </span>
                            <span className="feed-direction-card__count">
                                {t('dashboard.publicationCount', { count: item.publicationCount })}
                            </span>
                        </Link>
                    ))
                )}
            </div>
        </section>
    );
}
