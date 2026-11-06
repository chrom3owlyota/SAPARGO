import { useRef, useState } from 'react';
import { useInfiniteQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { query, request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { Page } from '../types';
import { DateTime, FormError, Guest, State } from '../components/ui';
interface Notification {
    id: string;
    type: string;
    read: boolean;
    createdAt: string;
    reason: string | null;
    endsAt: string | null;
    restrictionType: string | null;
    from: string | null;
    to: string | null;
    link: string | null;
}
export default function NotificationsPage() {
    const { account } = useSession();
    const { t } = useLanguage();
    const client = useQueryClient();
    const navigate = useNavigate();
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState('');
    const lock = useRef(false);
    const results = useInfiniteQuery({
        queryKey: ['notifications', account?.id],
        enabled: !!account,
        initialPageParam: 0,
        queryFn: ({ pageParam, signal }) =>
            request<Page<Notification>>(query('/api/notifications', { page: pageParam, size: 20 }), {
                signal,
            }),
        getNextPageParam: (last) =>
            (last.page + 1) * last.size < last.totalElements ? last.page + 1 : undefined,
    });
    async function open(item: Notification) {
        if (lock.current) return;
        lock.current = true;
        setBusy(item.id);
        setError(undefined);
        try {
            if (!item.read) await request(`/api/notifications/${item.id}/read`, { method: 'POST' });
            await Promise.all([
                client.invalidateQueries({ queryKey: ['notifications'] }),
                client.invalidateQueries({ queryKey: ['notification-count'] }),
            ]);
            if (item.link) {
                const url = new URL(item.link, window.location.origin);
                if (
                    url.origin === window.location.origin &&
                    ['/details.html', '/profile.html', '/complaints.html'].includes(url.pathname)
                )
                    navigate(url.pathname + url.search);
            }
        } catch (caught) {
            setError(caught);
        } finally {
            lock.current = false;
            setBusy('');
        }
    }
    return (
        <div className="sg-page">
            <div className="sg-container account-section">
                <h1>{t('future.notifications.title')}</h1>
                <FormError error={error} />
                {!account ? (
                    <Guest next="/notifications.html" />
                ) : results.isPending ? (
                    <State />
                ) : results.isError ? (
                    <State state="error" retry={() => void results.refetch()} />
                ) : !results.data.pages[0].totalElements ? (
                    <State state="empty" title="notifications.empty" />
                ) : (
                    <div className="integration-list">
                        {results.data.pages
                            .flatMap((page) => page.items)
                            .map((item) => (
                                <article
                                    className={`sg-card integration-card${item.read ? '' : ' notification-unread'}`}
                                    key={item.id}
                                >
                                    <h2>{t(`notifications.types.${item.type}`)}</h2>
                                    {item.from && (
                                        <p>
                                            {item.from} → {item.to}
                                        </p>
                                    )}
                                    {item.reason && <p>{item.reason}</p>}
                                    {item.restrictionType && (
                                        <p>
                                            {t(`moderation.types.${item.restrictionType}`)} ·{' '}
                                            {item.endsAt ? (
                                                <DateTime value={item.endsAt} />
                                            ) : (
                                                t('moderation.permanent')
                                            )}
                                        </p>
                                    )}
                                    <p className="sg-muted">
                                        <DateTime value={item.createdAt} />
                                    </p>
                                    <button
                                        className="sg-btn sg-btn--outline"
                                        disabled={!!busy}
                                        onClick={() => void open(item)}
                                    >
                                        {t(item.link ? 'my.open' : 'notifications.read')}
                                    </button>
                                </article>
                            ))}
                        {results.hasNextPage && (
                            <button
                                className="sg-btn sg-btn--outline"
                                disabled={results.isFetchingNextPage}
                                onClick={() => void results.fetchNextPage()}
                            >
                                {t('feed.loadMore')}
                            </button>
                        )}
                    </div>
                )}
            </div>
        </div>
    );
}
