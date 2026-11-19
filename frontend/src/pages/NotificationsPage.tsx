import { useRef, useState } from 'react';
import { useInfiniteQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { query, request } from '../api';
import { useSession } from '../session';
import { hasTranslation, useLanguage } from '../i18n';
import type { Page } from '../types';
import { DateTime, FormError, Guest, State } from '../components/ui';
import { usePublicationLink } from '../navigation/publicationReturn';
import { useListDepth } from '../navigation/useListDepth';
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
export function notificationLink(link: string | null, origin: string) {
    if (!link) return null;
    try {
        const url = new URL(link, origin);
        return url.origin === origin &&
            ['/details.html', '/profile.html', '/complaints.html', '/user.html'].includes(url.pathname)
            ? url.pathname + url.search + url.hash
            : null;
    } catch {
        return null;
    }
}
const transportEvents = [
    'REQUEST_RECEIVED',
    'PRICE_OFFERED',
    'REQUEST_ACCEPTED',
    'REQUEST_REJECTED',
    'OFFER_RECEIVED',
    'OFFER_ACCEPTED',
    'OFFER_NOT_SELECTED',
    'ORDER_CANCELLED',
    'ORDER_COMPLETED',
    'REQUEST_CLOSED',
];
export default function NotificationsPage() {
    const { account } = useSession();
    const { t } = useLanguage();
    const client = useQueryClient();
    const navigate = useNavigate();
    const publicationLink = usePublicationLink();
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState('');
    const lock = useRef(false);
    const results = useInfiniteQuery({
        queryKey: ['notifications', account?.id],
        enabled: !!account,
        refetchInterval: account ? 60000 : false,
        initialPageParam: 0,
        queryFn: ({ pageParam, signal }) =>
            request<Page<Notification>>(query('/api/notifications', { page: pageParam, size: 20 }), {
                signal,
            }),
        getNextPageParam: (last) =>
            (last.page + 1) * last.size < last.totalElements ? last.page + 1 : undefined,
    });
    const loadMore = useListDepth(results);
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
            const link = notificationLink(item.link, window.location.origin);
            if (link) navigate(publicationLink(link));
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
                                    <h2>
                                        {t(
                                            hasTranslation(`notifications.types.${item.type}`)
                                                ? `notifications.types.${item.type}`
                                                : 'notifications.generic',
                                        )}
                                    </h2>
                                    {item.from && (
                                        <p>
                                            {item.from} → {item.to}
                                        </p>
                                    )}
                                    {item.reason && (
                                        <p>
                                            {transportEvents.includes(item.type) &&
                                            hasTranslation(`notifications.reasons.${item.reason}`)
                                                ? t(`notifications.reasons.${item.reason}`)
                                                : item.reason}
                                        </p>
                                    )}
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
                                        disabled={
                                            !!busy ||
                                            (item.read &&
                                                !notificationLink(item.link, window.location.origin))
                                        }
                                        onClick={() => void open(item)}
                                    >
                                        {t(
                                            notificationLink(item.link, window.location.origin)
                                                ? 'my.open'
                                                : item.read
                                                  ? 'notifications.read'
                                                  : 'notifications.markRead',
                                        )}
                                    </button>
                                </article>
                            ))}
                        {results.hasNextPage && (
                            <button
                                className="sg-btn sg-btn--outline"
                                disabled={results.isFetchingNextPage}
                                onClick={() => void loadMore()}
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
