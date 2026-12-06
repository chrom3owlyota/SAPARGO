import { useLayoutEffect, useRef, useState, useSyncExternalStore } from 'react';
import { useInfiniteQuery, useQuery, useQueryClient } from '@tanstack/react-query';
import { useLocation, useNavigate, useSearchParams } from 'react-router';
import { query, request } from '../api';
import { useSession } from '../session';
import { hasTranslation, locales, useLanguage } from '../i18n';
import { useLayout } from '../layout';
import type { Page } from '../types';
import { DateTime, FormError, Guest, Icon, State } from '../components/ui';
import { BackLink } from '../components/Back';
import { notificationsBackPath } from '../navigation/notificationsReturn';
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
    requestKind: string | null;
    publicId: string | null;
}
const categories = ['ALL', 'REQUESTS', 'OFFERS', 'TRANSPORT'] as const;
type Category = (typeof categories)[number];
interface Summary {
    counts: Record<Category, number>;
    unreadCount: number;
}
const attentionTypes = new Set([
    'REQUEST_RECEIVED',
    'PRICE_OFFERED',
    'OFFER_RECEIVED',
    'CARGO_OFFER_RECEIVED',
]);
const successTypes = new Set([
    'REQUEST_ACCEPTED',
    'OFFER_ACCEPTED',
    'CARGO_OFFER_ACCEPTED',
    'ORDER_COMPLETED',
    'ACCOUNT_RESTRICTION_LIFTED',
    'VEHICLE_RESTRICTION_LIFTED',
    'COMPLAINT_RESOLVED',
]);
const expiredTypes = new Set(['OFFER_NOT_SELECTED', 'CARGO_OFFER_NOT_SELECTED', 'REQUEST_CLOSED']);
const dangerTypes = new Set([
    'REQUEST_REJECTED',
    'OFFER_REJECTED',
    'ORDER_CANCELLED',
    'ORDER_CANCELLED_BY_ADMIN',
    'ACCOUNT_RESTRICTED',
    'VEHICLE_RESTRICTED',
    'LISTING_REMOVED',
    'REVIEW_HIDDEN',
]);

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
function subscribeMobile(onChange: () => void) {
    const media = matchMedia('(max-width: 767px)');
    media.addEventListener('change', onChange);
    return () => media.removeEventListener('change', onChange);
}
const getMobile = () => matchMedia('(max-width: 767px)').matches;
const getServerMobile = () => false;
function NotificationDay({ value }: { value: string }) {
    const { language, t } = useLanguage();
    const date = new Date(`${value}T12:00:00+06:00`);
    const year = date.getUTCFullYear();
    const showYear = year !== new Date(Date.now() + 6 * 60 * 60 * 1000).getUTCFullYear();
    const label =
        language === 'ky'
            ? t('calendar.dayLabel', {
                  weekday: t(`calendar.weekdays.${(date.getUTCDay() + 6) % 7}`),
                  day: date.getUTCDate(),
                  month: t(`calendar.months.${date.getUTCMonth()}`).toLowerCase(),
              }) + (showYear ? `, ${year}` : '')
            : new Intl.DateTimeFormat(locales[language], {
                  timeZone: 'Asia/Bishkek',
                  weekday: 'short',
                  day: 'numeric',
                  month: 'long',
                  ...(showYear ? { year: 'numeric' as const } : {}),
              }).format(date);
    return <time dateTime={value}>{label}</time>;
}
function NotificationIcon({ type }: { type: string }) {
    const tone = successTypes.has(type)
        ? 'success'
        : dangerTypes.has(type)
          ? 'danger'
          : expiredTypes.has(type)
            ? 'muted'
            : attentionTypes.has(type)
              ? 'accent'
              : 'muted';
    return (
        <span className={`notification-row__icon notification-row__icon--${tone}`}>
            {tone === 'success' || tone === 'danger' ? (
                <svg
                    viewBox="0 0 24 24"
                    width="22"
                    height="22"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="1.8"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                >
                    <circle cx="12" cy="12" r="9" />
                    <path d={tone === 'success' ? 'm8 12 3 3 5-6' : 'm9 9 6 6m0-6-6 6'} />
                </svg>
            ) : (
                <Icon
                    name={expiredTypes.has(type) ? 'clock' : attentionTypes.has(type) ? 'package' : 'bell'}
                    size={22}
                />
            )}
        </span>
    );
}

export default function NotificationsPage() {
    const session = useSession();
    return <NotificationInbox key={`${session.account?.id}:${session.role}`} session={session} />;
}

function NotificationInbox({ session }: { session: ReturnType<typeof useSession> }) {
    const { account, role, pending: sessionPending, error: sessionError, refresh: refreshAccount } = session;
    const inboxRole = role.toUpperCase();
    const scope = [account?.id, role] as const;
    const { t, language } = useLanguage();
    const { choice } = useLayout();
    const narrow = useSyncExternalStore(subscribeMobile, getMobile, getServerMobile);
    const mobile = choice === 'mobile' || (choice === 'auto' && narrow);
    const client = useQueryClient();
    const navigate = useNavigate();
    const location = useLocation();
    const publicationLink = usePublicationLink();
    const [params, setParams] = useSearchParams();
    const rawCategory = params.get('category');
    const category: Category = categories.includes(rawCategory as Category)
        ? (rawCategory as Category)
        : 'ALL';
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState('');
    const [readAllDone, setReadAllDone] = useState(false);
    const lock = useRef(false);
    const mounted = useRef(false);
    useLayoutEffect(() => {
        mounted.current = true;
        return () => {
            mounted.current = false;
        };
    }, []);
    const results = useInfiniteQuery({
        queryKey: ['notifications', ...scope, category],
        enabled: !!account,
        refetchInterval: account ? 60000 : false,
        initialPageParam: 0,
        queryFn: ({ pageParam, signal }) =>
            request<Page<Notification>>(
                query('/api/notifications', { page: pageParam, size: 20, category, role: inboxRole }),
                { signal },
            ),
        getNextPageParam: (last) =>
            (last.page + 1) * last.size < last.totalElements ? last.page + 1 : undefined,
    });
    const summary = useQuery({
        queryKey: ['notification-summary', ...scope],
        enabled: !!account,
        refetchInterval: account ? 60000 : false,
        queryFn: ({ signal }) =>
            request<Summary>(query('/api/notifications/summary', { role: inboxRole }), { signal }),
    });
    const actions = useQuery({
        queryKey: ['notification-actions', ...scope, category],
        enabled: !!account && !mobile,
        refetchInterval: 60000,
        refetchOnMount: 'always',
        queryFn: ({ signal }) =>
            request<Notification[]>(query('/api/notifications/actions', { category, role: inboxRole }), {
                signal,
            }),
    });
    const loadMore = useListDepth(results);
    const items = [
        ...new Map(
            results.data?.pages.flatMap((page) => page.items).map((item) => [item.id, item]) ?? [],
        ).values(),
    ];
    const actionItems = mobile ? [] : (actions.data ?? []);
    const actionIds = new Set(actionItems.map((item) => item.id));
    const dated = new Map<string, Notification[]>();
    for (const item of items) {
        if (actionIds.has(item.id)) continue;
        const date = new Date(item.createdAt);
        const day = Number.isNaN(date.getTime())
            ? 'unknown'
            : new Date(date.getTime() + 6 * 60 * 60 * 1000).toISOString().slice(0, 10);
        const group = dated.get(day) ?? [];
        group.push(item);
        dated.set(day, group);
    }
    function choose(next: Category) {
        if (next === category) return;
        setParams(
            (current) => {
                const updated = new URLSearchParams(current);
                if (next === 'ALL') updated.delete('category');
                else updated.set('category', next);
                updated.delete('pages');
                return updated;
            },
            { state: location.state },
        );
        setError(undefined);
    }
    async function refresh() {
        await Promise.all([
            client.invalidateQueries({ queryKey: ['notifications', ...scope] }),
            client.invalidateQueries({ queryKey: ['notification-count', ...scope] }),
            client.invalidateQueries({ queryKey: ['notification-summary', ...scope] }),
            client.invalidateQueries({ queryKey: ['notification-actions', ...scope] }),
        ]);
    }
    async function open(item: Notification) {
        if (lock.current) return;
        lock.current = true;
        setBusy(item.id);
        setError(undefined);
        try {
            if (!item.read) {
                await request(query(`/api/notifications/${item.id}/read`, { role: inboxRole }), {
                    method: 'POST',
                });
                await refresh();
            }
            const link = notificationLink(item.link, window.location.origin);
            if (link && mounted.current) navigate(publicationLink(link));
        } catch (caught) {
            setError(caught);
        } finally {
            lock.current = false;
            setBusy('');
        }
    }
    async function markAllRead() {
        if (lock.current) return;
        lock.current = true;
        setBusy('all');
        setError(undefined);
        setReadAllDone(false);
        try {
            await request(query('/api/notifications/read-all', { role: inboxRole }), { method: 'POST' });
            await refresh();
            setReadAllDone(true);
        } catch (caught) {
            setError(caught);
        } finally {
            lock.current = false;
            setBusy('');
        }
    }
    function rows(group: Notification[], actionable = false) {
        return (
            <ul className={`notification-list${actionable ? ' notification-list--actions' : ''}`}>
                {group.map((item) => {
                    const title = t(
                        hasTranslation(`notifications.types.${item.type}`)
                            ? `notifications.types.${item.type}`
                            : 'notifications.generic',
                    );
                    const link = notificationLink(item.link, window.location.origin);
                    const reason =
                        item.reason &&
                        (hasTranslation(`notifications.reasons.${item.reason}`)
                            ? t(`notifications.reasons.${item.reason}`)
                            : item.reason);
                    const kindKey = `notifications.requestKinds.${item.requestKind}`;
                    const context = [
                        item.requestKind && hasTranslation(kindKey) ? t(kindKey) : null,
                        [item.from, item.to].filter(Boolean).join(' → '),
                        item.publicId,
                    ]
                        .filter(Boolean)
                        .join(' · ');
                    const date = new Date(item.createdAt);
                    return (
                        <li key={item.id}>
                            <button
                                type="button"
                                className={`notification-row${item.read ? '' : ' notification-row--unread'}`}
                                data-notification-id={item.id}
                                disabled={!!busy || (item.read && !link)}
                                aria-busy={busy === item.id}
                                onClick={() => void open(item)}
                            >
                                <NotificationIcon type={item.type} />
                                <span className="notification-row__body">
                                    <span className="notification-row__title">{title}</span>
                                    {context && (
                                        <span className="notification-row__description">{context}</span>
                                    )}
                                    {reason && (
                                        <span className="notification-row__description">{reason}</span>
                                    )}
                                    {item.restrictionType && (
                                        <span className="notification-row__description">
                                            {t(`moderation.types.${item.restrictionType}`)} ·{' '}
                                            {item.endsAt ? (
                                                <DateTime value={item.endsAt} />
                                            ) : (
                                                t('moderation.permanent')
                                            )}
                                        </span>
                                    )}
                                    {!item.read && (
                                        <span className="sg-visually-hidden">
                                            {t('notifications.unread')}
                                        </span>
                                    )}
                                </span>
                                {!Number.isNaN(date.getTime()) && (
                                    <time className="notification-row__time" dateTime={item.createdAt}>
                                        {new Intl.DateTimeFormat(locales[language], {
                                            timeZone: 'Asia/Bishkek',
                                            ...(actionable ? { weekday: 'short' as const } : {}),
                                            hour: '2-digit',
                                            minute: '2-digit',
                                        }).format(date)}
                                    </time>
                                )}
                                {actionable && (
                                    <span className="notification-row__action">
                                        {t(
                                            item.type === 'REQUEST_RECEIVED'
                                                ? 'notifications.openRequest'
                                                : item.type === 'PRICE_OFFERED'
                                                  ? 'notifications.openPrice'
                                                  : 'notifications.openOffer',
                                        )}
                                    </span>
                                )}
                            </button>
                        </li>
                    );
                })}
            </ul>
        );
    }
    return (
        <div className="sg-page notifications-page">
            <header className="notifications__toolbar">
                <div className="sg-container notifications">
                    <div className="notifications__head">
                        <div className="notifications__title">
                            {mobile && (
                                <BackLink
                                    className="sg-inline-action"
                                    aria-label={t('common.back')}
                                    to={notificationsBackPath(params, location.state)}
                                    replace
                                />
                            )}
                            <h1>{t('future.notifications.title')}</h1>
                        </div>
                        {account && (
                            <button
                                type="button"
                                className="sg-btn sg-btn--outline notifications__read-all"
                                disabled={
                                    !!busy ||
                                    summary.data?.unreadCount === 0 ||
                                    (!summary.data && !items.some((item) => !item.read))
                                }
                                aria-label={t('notifications.readAll')}
                                aria-busy={busy === 'all'}
                                title={t('notifications.readAll')}
                                onClick={() => void markAllRead()}
                            >
                                <Icon name="check" size={20} />
                                <span>
                                    {t(busy === 'all' ? 'notifications.readingAll' : 'notifications.readAll')}
                                </span>
                            </button>
                        )}
                    </div>
                    {account && (
                        <div
                            className="notifications__filters"
                            role="group"
                            aria-label={t('notifications.filterLabel')}
                        >
                            {categories.map((value) => {
                                const count =
                                    summary.data?.counts[value] ??
                                    (value === 'ALL' && category === 'ALL'
                                        ? results.data?.pages[0]?.totalElements
                                        : undefined);
                                return (
                                    <button
                                        key={value}
                                        type="button"
                                        className={`notifications__filter${value === category ? ' is-active' : ''}`}
                                        aria-pressed={value === category}
                                        onClick={() => choose(value)}
                                    >
                                        {t(`notifications.categories.${value}`)}
                                        {count != null && count > 0 ? <span> · {count}</span> : null}
                                    </button>
                                );
                            })}
                        </div>
                    )}
                </div>
            </header>
            <div className="sg-container notifications">
                <FormError error={error} />
                {readAllDone && (
                    <p className="sg-visually-hidden" role="status">
                        {t('notifications.readAllDone')}
                    </p>
                )}
                {summary.isError && account && (
                    <button
                        type="button"
                        className="sg-link-btn notifications__retry-counts"
                        onClick={() => void summary.refetch()}
                    >
                        {t('notifications.retryCounts')}
                    </button>
                )}
                {sessionPending ? (
                    <State />
                ) : sessionError ? (
                    <State state="error" retry={() => void refreshAccount().catch(setError)} />
                ) : !account ? (
                    <Guest next={location.pathname + location.search + location.hash} />
                ) : results.isPending || (!mobile && actions.isPending) ? (
                    <State />
                ) : !items.length &&
                  !actionItems.length &&
                  (results.isError || (!mobile && actions.isError)) ? (
                    <State
                        state="error"
                        retry={() => void Promise.all([results.refetch(), !mobile && actions.refetch()])}
                    />
                ) : !items.length && !actionItems.length ? (
                    <State
                        state="empty"
                        title={category === 'ALL' ? 'notifications.empty' : 'notifications.emptyCategory'}
                    />
                ) : (
                    <div className="notifications__groups" aria-busy={!!busy}>
                        {actionItems.length > 0 && (
                            <section
                                className="notification-group notification-group--actions"
                                aria-labelledby="notification-actions"
                            >
                                <h2 id="notification-actions" className="notification-group__title">
                                    {t('notifications.requiresAction')} · {actionItems.length}
                                </h2>
                                {rows(actionItems, true)}
                            </section>
                        )}
                        {[...dated].map(([day, group]) => (
                            <section
                                className="notification-group"
                                key={day}
                                aria-labelledby={`notifications-${day}`}
                            >
                                <h2 id={`notifications-${day}`} className="notification-group__title">
                                    {day === 'unknown' ? (
                                        t('notifications.unknownDate')
                                    ) : (
                                        <NotificationDay value={day} />
                                    )}
                                </h2>
                                {rows(group)}
                            </section>
                        ))}
                        {!mobile && actions.isError && (
                            <State state="error" retry={() => void actions.refetch()} />
                        )}
                        {results.isError && (
                            <State
                                state="error"
                                retry={() =>
                                    void (results.isFetchNextPageError ? loadMore() : results.refetch())
                                }
                            />
                        )}
                        {results.hasNextPage && !results.isError && (
                            <button
                                type="button"
                                className="sg-btn sg-btn--outline notifications__load-more"
                                disabled={results.isFetching}
                                onClick={() => void loadMore()}
                            >
                                {t(results.isFetchingNextPage ? 'states.loading' : 'feed.loadMore')}
                            </button>
                        )}
                    </div>
                )}
            </div>
        </div>
    );
}
