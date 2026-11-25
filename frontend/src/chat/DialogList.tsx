import { useEffect, useRef, type MouseEvent } from 'react';
import { useInfiniteQuery } from '@tanstack/react-query';
import { Link, useLocation, useSearchParams } from 'react-router';
import { query, request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import type { Page } from '../types';
import { Avatar, State } from '../components/ui';
import { activity, chatUrl, sameDay } from './chat';
import { useListDepth } from '../navigation/useListDepth';
import type { ChatSummary } from './types';

export function DialogList({ selected }: { selected: string }) {
    const { account } = useSession();
    const { t, language } = useLanguage();
    const [params, setParams] = useSearchParams();
    const location = useLocation();
    const listPosition = useRef<{ key: string; scroll: number; offset: number }>(null);

    function rememberPosition(event: MouseEvent<HTMLAnchorElement>, key: string) {
        if (
            document.documentElement.dataset.layout !== 'mobile' ||
            event.defaultPrevented ||
            event.button !== 0 ||
            event.metaKey ||
            event.ctrlKey ||
            event.shiftKey ||
            event.altKey
        )
            return;
        listPosition.current = {
            key,
            scroll: window.scrollY,
            offset: event.currentTarget.getBoundingClientRect().top,
        };
    }

    useEffect(() => {
        if (selected || !listPosition.current) return;
        const position = listPosition.current;
        let restoreFrame = 0;
        // Wait for the router's scroll reset and for the list to be visible again.
        const frame = window.requestAnimationFrame(() => {
            restoreFrame = window.requestAnimationFrame(() => {
                listPosition.current = null;
                if (document.documentElement.dataset.layout !== 'mobile') return;
                const card = document.getElementById(`chat-dialog-${position.key}`);
                const top = card
                    ? window.scrollY + card.getBoundingClientRect().top - position.offset
                    : position.scroll;
                window.scrollTo({ top: Math.max(0, top), behavior: 'instant' });
            });
        });
        return () => {
            window.cancelAnimationFrame(frame);
            window.cancelAnimationFrame(restoreFrame);
        };
    }, [selected]);

    const search = params.get('q') || '';
    const filter = ['trips', 'parcels'].includes(params.get('filter') || '') ? params.get('filter')! : 'all';
    const dialogs = useInfiniteQuery({
        queryKey: ['chats', account?.id],
        enabled: !!account,
        initialPageParam: 0,
        queryFn: ({ pageParam, signal }) =>
            request<Page<ChatSummary>>(query('/api/chats', { page: pageParam, size: 20 }), { signal }),
        getNextPageParam: (last) =>
            (last.page + 1) * last.size < last.totalElements ? last.page + 1 : undefined,
        refetchInterval: 20000,
    });
    const loadMore = useListDepth(dialogs);
    // The API paginates conversations. Search must also inspect later pages before
    // reporting that no dialog matches; changing filters must never lose a chat.
    const filtering = !!search.trim() || filter !== 'all';
    useEffect(() => {
        if (filtering && dialogs.hasNextPage && !dialogs.isFetching && !dialogs.isError)
            void dialogs.fetchNextPage();
    }, [
        filtering,
        dialogs.data,
        dialogs.hasNextPage,
        dialogs.isFetching,
        dialogs.isError,
        dialogs.fetchNextPage,
    ]);
    const items = dialogs.data?.pages.flatMap((page) => page.items) || [];
    const needle = search.trim().normalize('NFKC').toLocaleLowerCase();
    const visible = items.filter((item) => {
        const category = ['PARCEL', 'PARCEL_ORDER'].includes(item.orderType)
            ? 'parcels'
            : ['PASSENGER', 'RIDE', 'FREE_TRANSPORT'].includes(item.orderType)
              ? 'trips'
              : 'other';
        const text = [item.interlocutor.name, item.from, item.to]
            .join(' ')
            .normalize('NFKC')
            .toLocaleLowerCase();
        return (filter === 'all' || filter === category) && text.includes(needle);
    });
    function update(name: string, value: string) {
        setParams(
            (current) => {
                const next = new URLSearchParams(current);
                if (value && value !== 'all') next.set(name, value);
                else next.delete(name);
                return next;
            },
            { replace: true },
        );
    }
    return (
        <nav className="chat-dialogs" aria-label={t('chat.title')}>
            <div className="chat-dialogs__tools">
                <label className="sg-visually-hidden" htmlFor="chat-search">
                    {t('chat.search')}
                </label>
                <input
                    id="chat-search"
                    className="sg-input chat-search"
                    type="search"
                    value={search}
                    placeholder={t('chat.search')}
                    onChange={(event) => update('q', event.target.value)}
                />
                <div className="chat-filters" role="group" aria-label={t('chat.filterLabel')}>
                    {(['all', 'trips', 'parcels'] as const).map((value) => (
                        <button
                            key={value}
                            type="button"
                            className={`chat-filter${filter === value ? ' is-active' : ''}`}
                            aria-pressed={filter === value}
                            onClick={() => update('filter', value)}
                        >
                            {t(`chat.filters.${value}`)}
                        </button>
                    ))}
                </div>
            </div>
            {dialogs.isPending ? (
                <State />
            ) : dialogs.isError ? (
                <State state="error" retry={() => void dialogs.refetch()} />
            ) : !visible.length && !(filtering && dialogs.hasNextPage) ? (
                <State
                    state="empty"
                    title={items.length ? 'chat.noResults' : 'chat.empty'}
                    text={items.length ? undefined : 'chat.emptyText'}
                />
            ) : null}
            <ul className="chat-dialogs__list">
                {visible.map((item) => {
                    const key = `${item.orderType}:${item.orderId}`;
                    const last = item.lastMessage;
                    const active = key === selected;
                    return (
                        <li key={key}>
                            <Link
                                className={`chat-dialog${active ? ' is-active' : ''}${item.unreadCount ? ' is-unread' : ''}`}
                                to={chatUrl(
                                    item.orderType,
                                    item.orderId,
                                    location.pathname + location.search,
                                )}
                                id={`chat-dialog-${key}`}
                                onClick={(event) => rememberPosition(event, key)}
                                aria-current={active ? 'page' : undefined}
                            >
                                <Avatar name={item.interlocutor.name} userId={item.interlocutor.id} />
                                <span className="chat-dialog__body">
                                    <span className="chat-dialog__top">
                                        <strong className="chat-dialog__name">
                                            {item.interlocutor.name}
                                        </strong>
                                        {item.lastActivityAt && (
                                            <time
                                                className="chat-dialog__time"
                                                dateTime={item.lastActivityAt}
                                            >
                                                {sameDay(item.lastActivityAt, new Date().toISOString())
                                                    ? t('chat.today')
                                                    : activity(item.lastActivityAt, language)}
                                            </time>
                                        )}
                                    </span>
                                    <span className="chat-dialog__order">
                                        {t(`chat.types.${item.orderType}`)}
                                        {item.from && ` · ${item.from}${item.to ? ` → ${item.to}` : ''}`}
                                    </span>
                                    <span className="chat-dialog__bottom">
                                        <span className="chat-dialog__preview">
                                            {last ? (
                                                <>
                                                    {last.automatic ? (
                                                        <em>{t('chat.autoLabel')}: </em>
                                                    ) : (
                                                        last.mine && <span>{t('chat.you')}: </span>
                                                    )}
                                                    {last.text}
                                                </>
                                            ) : (
                                                <span className="sg-muted">{t('chat.noMessagesShort')}</span>
                                            )}
                                        </span>
                                        {item.unreadCount > 0 ? (
                                            <span
                                                className="chat-dialog__unread"
                                                aria-label={t('chat.unreadMessages', {
                                                    count: item.unreadCount,
                                                })}
                                            >
                                                {item.unreadCount > 99 ? '99+' : item.unreadCount}
                                            </span>
                                        ) : null}
                                        <span className={`chat-status${item.canSend ? ' is-open' : ''}`}>
                                            {t(item.canSend ? 'chat.active' : 'chat.closedShort')}
                                        </span>
                                    </span>
                                </span>
                            </Link>
                        </li>
                    );
                })}
            </ul>
            {dialogs.hasNextPage && (
                <button
                    className="sg-btn sg-btn--outline chat-dialogs__more"
                    disabled={dialogs.isFetchingNextPage}
                    onClick={() => void loadMore()}
                >
                    {t(dialogs.isFetchingNextPage ? 'states.loading' : 'feed.loadMore')}
                </button>
            )}
        </nav>
    );
}
