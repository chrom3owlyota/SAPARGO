import { useInfiniteQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { query, request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import type { Page } from '../types';
import { Avatar, State } from '../components/ui';
import { activity, chatUrl } from './chat';
import type { ChatSummary } from './types';

export function DialogList({ selected }: { selected: string }) {
    const { account } = useSession();
    const { t, language } = useLanguage();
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
    if (dialogs.isPending) return <State />;
    if (dialogs.isError) return <State state="error" retry={() => void dialogs.refetch()} />;
    const items = dialogs.data.pages.flatMap((page) => page.items);
    if (!items.length) return <State state="empty" title="chat.empty" text="chat.emptyText" />;
    return (
        <nav className="chat-dialogs" aria-label={t('chat.title')}>
            <ul className="chat-dialogs__list">
                {items.map((item) => {
                    const key = `${item.orderType}:${item.orderId}`;
                    const last = item.lastMessage;
                    const active = key === selected;
                    return (
                        <li key={key}>
                            <Link
                                className={`chat-dialog${active ? ' is-active' : ''}${item.unreadCount ? ' is-unread' : ''}`}
                                to={chatUrl(item.orderType, item.orderId)}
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
                                                {activity(item.lastActivityAt, language)}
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
                                        ) : (
                                            !item.canSend && (
                                                <span className="chat-dialog__closed">
                                                    {t('chat.closedShort')}
                                                </span>
                                            )
                                        )}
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
                    onClick={() => void dialogs.fetchNextPage()}
                >
                    {t('feed.loadMore')}
                </button>
            )}
        </nav>
    );
}