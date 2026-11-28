import { Fragment, useCallback, useEffect, useLayoutEffect, useRef, useState, type FormEvent } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useLocation, useSearchParams } from 'react-router';
import { ApiError, query, request } from '../api';
import { hasTranslation, useLanguage } from '../i18n';
import { useLayout } from '../layout';
import { useSession } from '../session';
import { Avatar, DateTime, Icon, State } from '../components/ui';
import { usePublicationLink } from '../navigation/publicationReturn';
import { usePublicProfileLink } from '../navigation/profileReturn';
import { chatListUrl, chatPath, clock, MAX_LENGTH, merge, newId, sameDay } from './chat';
import { Completion } from './Completion';
import type { ChatHeader, ChatMessage, ChatMessagePage, PendingMessage } from './types';

const POLL_MS = 4000;
const PAGE = 30;

function errorKey(code: string) {
    return hasTranslation(`errors.${code}`) ? `errors.${code}` : 'errors.request_failed';
}
export function Conversation({ type, id }: { type: string; id: string }) {
    const { t, language } = useLanguage();
    const { account } = useSession();
    const { choice } = useLayout();
    const [params] = useSearchParams();
    const listUrl = chatListUrl(params);
    const { state } = useLocation();
    const publicationLink = usePublicationLink();
    const profileLink = usePublicProfileLink();
    const client = useQueryClient();
    const path = chatPath(type, id);
    const header = useQuery({
        queryKey: ['chat', account?.id, type, id],
        enabled: !!account,
        queryFn: ({ signal }) => request<ChatHeader>(path, { signal }),
        refetchInterval: (current) => (current.state.data?.canSend === false ? false : 30000),
    });
    const closed = header.data?.canSend === false;
    const [messages, setMessages] = useState<ChatMessage[]>([]);
    const [pending, setPending] = useState<PendingMessage[]>([]);
    const [status, setStatus] = useState<'loading' | 'ready' | 'error'>('loading');
    const [loadError, setLoadError] = useState('');
    const [attempt, setAttempt] = useState(0);
    const [hasMore, setHasMore] = useState(false);
    const [older, setOlder] = useState<'idle' | 'loading' | 'error'>('idle');
    const [offline, setOffline] = useState(false);
    const [fresh, setFresh] = useState(false);
    const [text, setText] = useState('');
    const [peerRead, setPeerRead] = useState(0);
    const listRef = useRef<HTMLDivElement>(null);
    const inputRef = useRef<HTMLTextAreaElement>(null);
    const lastId = useRef(0);
    const readSent = useRef(0);
    const lastIncoming = useRef(0);
    const restore = useRef<{ height: number; top: number } | null>(null);
    const stick = useRef(false);
    const pollNow = useRef<() => void>(() => undefined);

    const nearBottom = () => {
        const list = listRef.current;
        return !list || list.scrollHeight - list.scrollTop - list.clientHeight < 80;
    };
    const add = useCallback((incoming: ChatMessage[], follow = false, advance = true) => {
        if (!incoming.length) return;
        if (advance) lastId.current = Math.max(lastId.current, ...incoming.map((message) => message.id));
        lastIncoming.current = Math.max(
            lastIncoming.current,
            ...incoming.filter((message) => !message.mine).map((message) => message.id),
        );
        const own = new Set(
            incoming.filter((message) => message.mine).map((message) => message.clientMessageId),
        );
        setPending((current) => current.filter((item) => !own.has(item.clientMessageId)));
        setMessages((current) => {
            const known = new Set(current.map((message) => message.id));
            const added = incoming.filter((message) => !known.has(message.id));
            if (added.length && !restore.current) {
                if (follow || nearBottom() || added.some((message) => message.mine)) stick.current = true;
                else setFresh(true);
            }
            return merge(current, incoming);
        });
    }, []);
    const seePeerRead = useCallback((value?: number) => {
        if (value) setPeerRead((current) => Math.max(current, value));
    }, []);
    useEffect(() => {
        seePeerRead(header.data?.interlocutorLastReadMessageId);
    }, [header.data, seePeerRead]);
    const markRead = useCallback(() => {
        if (document.visibilityState !== 'visible' || lastIncoming.current <= readSent.current) return;
        const target = lastIncoming.current;
        readSent.current = target;
        void request(`${path}/read`, { method: 'POST', body: { lastMessageId: target } })
            .then(() =>
                Promise.all([
                    client.invalidateQueries({ queryKey: ['chat-unread'] }),
                    client.invalidateQueries({ queryKey: ['chats'] }),
                ]),
            )
            .catch(() => {
                readSent.current = Math.min(readSent.current, target - 1);
            });
    }, [client, path]);

    useEffect(() => {
        const controller = new AbortController();
        setStatus('loading');
        request<ChatMessagePage>(query(`${path}/messages`, { limit: PAGE }), { signal: controller.signal })
            .then((page) => {
                lastId.current = 0;
                lastIncoming.current = 0;
                readSent.current = 0;
                stick.current = true;
                setMessages([]);
                setPeerRead(page.interlocutorLastReadMessageId || 0);
                setHasMore(page.hasMore);
                add(page.items, true);
                setStatus('ready');
            })
            .catch((error) => {
                if (controller.signal.aborted) return;
                setLoadError(error instanceof ApiError ? error.code : 'network_error');
                setStatus('error');
            });
        return () => controller.abort();
    }, [path, attempt, add]);

    useEffect(() => {
        if (status !== 'ready' || closed) return;
        let stopped = false;
        let running = false;
        let again = false;
        let failures = 0;
        let timer = 0;
        let controller: AbortController | undefined;
        const tick = async () => {
            window.clearTimeout(timer);
            if (stopped) return;
            if (running) {
                again = true;
                return;
            }
            running = true;
            let more = false;
            if (document.visibilityState === 'visible') {
                controller = new AbortController();
                try {
                    const page = await request<ChatMessagePage>(
                        query(`${path}/messages`, { after: lastId.current, limit: 100 }),
                        { signal: controller.signal },
                    );
                    if (stopped) return;
                    add(page.items);
                    seePeerRead(page.interlocutorLastReadMessageId);
                    markRead();
                    more = page.hasMore;
                    failures = 0;
                    setOffline(false);
                } catch (error) {
                    if (stopped) return;
                    if (error instanceof ApiError && ['chat_closed', 'not_found'].includes(error.code))
                        void header.refetch();
                    failures++;
                    setOffline(true);
                }
            }
            running = false;
            if (stopped) return;
            if (more || again) {
                again = false;
                void tick();
                return;
            }
            timer = window.setTimeout(tick, failures ? Math.min(30000, POLL_MS * 2 ** failures) : POLL_MS);
        };
        const visible = () => {
            if (document.visibilityState === 'visible') {
                void tick();
                markRead();
            }
        };
        const online = () => void tick();
        pollNow.current = () => void tick();
        timer = window.setTimeout(tick, POLL_MS);
        document.addEventListener('visibilitychange', visible);
        window.addEventListener('online', online);
        return () => {
            stopped = true;
            window.clearTimeout(timer);
            controller?.abort();
            document.removeEventListener('visibilitychange', visible);
            window.removeEventListener('online', online);
            pollNow.current = () => undefined;
        };
    }, [status, closed, path, add, markRead, seePeerRead]);

    useEffect(() => {
        if (status === 'ready') markRead();
    }, [messages, status, markRead]);

    useLayoutEffect(() => {
        const list = listRef.current;
        if (!list) return;
        if (restore.current) {
            list.scrollTop = list.scrollHeight - restore.current.height + restore.current.top;
            restore.current = null;
        } else if (stick.current) {
            list.scrollTop = list.scrollHeight;
            stick.current = false;
            setFresh(false);
        }
    }, [messages, pending, status]);

    useEffect(() => {
        const root = document.documentElement;
        const viewport = window.visualViewport;
        root.dataset.chat = 'open';
        const resize = () => {
            if (viewport) {
                root.style.setProperty('--chat-viewport', `${viewport.height}px`);
                root.style.setProperty('--chat-top', `${viewport.offsetTop}px`);
            }
            if (nearBottom() && listRef.current) listRef.current.scrollTop = listRef.current.scrollHeight;
        };
        resize();
        viewport?.addEventListener('resize', resize);
        viewport?.addEventListener('scroll', resize);
        return () => {
            viewport?.removeEventListener('resize', resize);
            viewport?.removeEventListener('scroll', resize);
            delete root.dataset.chat;
            root.style.removeProperty('--chat-viewport');
            root.style.removeProperty('--chat-top');
        };
    }, []);

    async function loadOlder() {
        const first = messages[0];
        if (!first || older === 'loading') return;
        setOlder('loading');
        try {
            const page = await request<ChatMessagePage>(
                query(`${path}/messages`, { before: first.id, limit: PAGE }),
            );
            const list = listRef.current;
            if (list && page.items.length)
                restore.current = { height: list.scrollHeight, top: list.scrollTop };
            setHasMore(page.hasMore);
            add(page.items);
            setOlder('idle');
        } catch {
            setOlder('error');
        }
    }
    function onScroll() {
        const list = listRef.current;
        if (!list) return;
        if (nearBottom()) setFresh(false);
        if (list.scrollTop < 60 && hasMore && older === 'idle') void loadOlder();
    }
    async function send(value: string, clientMessageId: string) {
        if (closed || !value.trim() || value.length > MAX_LENGTH) return;
        stick.current = true;
        setPending((current) => {
            const previous = current.find((item) => item.clientMessageId === clientMessageId);
            return [
                ...current.filter((item) => item.clientMessageId !== clientMessageId),
                {
                    clientMessageId,
                    text: value,
                    createdAt: previous?.createdAt || new Date().toISOString(),
                    failed: '',
                },
            ];
        });
        try {
            const message = await request<ChatMessage>(`${path}/messages`, {
                method: 'POST',
                body: { clientMessageId, text: value },
            });
            add([message], true, false);
            pollNow.current();
            void client.invalidateQueries({ queryKey: ['chats'] });
        } catch (error) {
            const code = error instanceof ApiError ? error.code : 'network_error';
            setPending((current) =>
                current.map((item) =>
                    item.clientMessageId === clientMessageId ? { ...item, failed: code } : item,
                ),
            );
            if (['chat_closed', 'chat_not_available', 'not_found'].includes(code)) void header.refetch();
        }
    }
    function submit(event?: FormEvent) {
        event?.preventDefault();
        const value = text;
        if (closed || !header.data || status !== 'ready' || !value.trim() || value.length > MAX_LENGTH)
            return;
        setText('');
        if (inputRef.current) inputRef.current.style.height = '';
        void send(value, newId());
        inputRef.current?.focus();
    }
    function resizeInput() {
        const input = inputRef.current;
        if (!input) return;
        input.style.height = 'auto';
        input.style.height = `${Math.min(input.scrollHeight, 160)}px`;
    }

    if (header.isError || status === 'error') {
        const code =
            header.error instanceof ApiError
                ? header.error.code
                : status === 'error'
                  ? loadError
                  : 'network_error';
        return (
            <div className="chat-conversation chat-conversation--state">
                <Link
                    className="chat-back sg-round-button"
                    to={listUrl}
                    state={{ chatListPosition: state?.chatListPosition }}
                    aria-label={t('chat.back')}
                >
                    <Icon name="arrow-left" size={20} />
                </Link>
                <State
                    state="error"
                    title={code === 'not_found' ? 'chat.notFound' : errorKey(code)}
                    retry={
                        ['not_found', 'chat_not_available'].includes(code)
                            ? undefined
                            : () => {
                                  void header.refetch();
                                  setAttempt((value) => value + 1);
                              }
                    }
                />
            </div>
        );
    }
    const info = header.data;
    const conditions = info?.conditions;
    const from = conditions?.area?.label || conditions?.from?.localityName || conditions?.from?.label;
    const to = conditions?.area ? null : conditions?.to?.localityName || conditions?.to?.label;
    const length = text.length;
    const completed = info?.orderStatus === 'COMPLETED';
    const trip = ['PASSENGER', 'RIDE'].includes(type);
    const stateLabel = closed
        ? t(completed ? (trip ? 'chat.tripCompleted' : 'chat.orderCompleted') : 'chat.closedShort')
        : t('chat.active');
    const quickReplies = [
        t(info?.myRole === 'DRIVER' ? 'chat.quick.available' : 'chat.quick.hello'),
        conditions?.departureAt
            ? t('chat.quick.departure', { time: clock(conditions.departureAt, language) })
            : t('chat.quick.thanks'),
        t('chat.quick.call'),
    ];
    const closedKey =
        info && hasTranslation(`chat.closed.${info.orderStatus}`)
            ? `chat.closed.${info.orderStatus}`
            : 'chat.closed.default';
    return (
        <div className="chat-conversation">
            <header className="chat-head">
                <Link
                    className="chat-back sg-round-button"
                    to={listUrl}
                    state={{ chatListPosition: state?.chatListPosition }}
                    aria-label={t('chat.back')}
                >
                    <Icon name="arrow-left" size={20} />
                </Link>
                {info ? (
                    <>
                        <Avatar name={info.interlocutor.name} userId={info.interlocutor.id} />
                        <div className="chat-head__text">
                            <Link className="chat-head__name" to={profileLink(info.interlocutor.id)}>
                                {info.interlocutor.name}
                            </Link>
                            <span className="chat-head__order">
                                {t(`chat.types.${info.orderType}`)}
                                {from && ` · ${from}${to ? ` → ${to}` : ''}`}
                                {(conditions?.departureAt || conditions?.date) && (
                                    <>
                                        {' · '}
                                        <DateTime
                                            value={(conditions.departureAt || conditions.date)!}
                                            dateOnly={!conditions.departureAt}
                                        />
                                    </>
                                )}
                            </span>
                            <span className={`chat-head__mobile-status${closed ? '' : ' is-open'}`}>
                                {stateLabel}
                            </span>
                        </div>
                        <span className={`chat-status chat-head__status${closed ? '' : ' is-open'}`}>
                            {t(closed ? 'chat.closedShort' : 'chat.active')}
                        </span>
                        <details className="chat-menu">
                            <summary className="sg-round-button" aria-label={t('chat.actions')}>
                                <svg
                                    width="24"
                                    height="24"
                                    viewBox="0 0 24 24"
                                    fill="currentColor"
                                    aria-hidden="true"
                                >
                                    <circle cx="5" cy="12" r="1.5" />
                                    <circle cx="12" cy="12" r="1.5" />
                                    <circle cx="19" cy="12" r="1.5" />
                                </svg>
                            </summary>
                            <div className="chat-menu__items">
                                <Link to={profileLink(info.interlocutor.id)}>{t('chat.profile')}</Link>
                                {info.link && (
                                    <Link to={publicationLink(info.link)}>{t('chat.openOrder')}</Link>
                                )}
                            </div>
                        </details>
                    </>
                ) : (
                    <span className="sg-spinner" aria-hidden="true" />
                )}
            </header>
            {info && (
                <div className="chat-order">
                    <div className="chat-order__text">
                        <strong>
                            {from ? `${from}${to ? ` → ${to}` : ''}` : t(`chat.types.${info.orderType}`)}
                        </strong>
                        <span>
                            {(conditions?.departureAt || conditions?.date) && (
                                <>
                                    <DateTime
                                        value={(conditions.departureAt || conditions.date)!}
                                        dateOnly={!conditions.departureAt}
                                    />
                                    {' · '}
                                </>
                            )}
                            {t(`chat.types.${info.orderType}`)}
                        </span>
                    </div>
                </div>
            )}
            {offline && (
                <p className="chat-offline" role="status">
                    {t('chat.offline')}
                </p>
            )}
            <div
                className="chat-messages"
                ref={listRef}
                onScroll={onScroll}
                role="log"
                aria-live="polite"
                aria-busy={status === 'loading'}
            >
                {status === 'loading' ? (
                    <State />
                ) : (
                    <>
                        {hasMore && (
                            <div className="chat-older">
                                {older === 'loading' ? (
                                    <span className="sg-spinner" aria-hidden="true" />
                                ) : (
                                    <button className="sg-link-btn" onClick={() => void loadOlder()}>
                                        {t(older === 'error' ? 'states.retryLoadMore' : 'chat.loadOlder')}
                                    </button>
                                )}
                            </div>
                        )}
                        {!messages.length && !pending.length && (
                            <p className="chat-empty sg-muted">
                                {t(closed ? 'chat.noMessagesClosed' : 'chat.noMessages')}
                            </p>
                        )}
                        {messages.map((message, index) => (
                            <Fragment key={message.id}>
                                {(index === 0 ||
                                    !sameDay(messages[index - 1].createdAt, message.createdAt)) && (
                                    <p className="chat-day">
                                        {sameDay(message.createdAt, new Date().toISOString()) ? (
                                            t('chat.today')
                                        ) : (
                                            <DateTime value={message.createdAt} dateOnly />
                                        )}
                                    </p>
                                )}
                                <div
                                    className={`chat-message${message.mine ? ' chat-message--mine' : ''}${message.automatic ? ' chat-message--auto' : ''}`}
                                >
                                    <div className="chat-bubble">
                                        {message.automatic && (
                                            <span className="chat-bubble__auto">
                                                <Icon name="clock" size={14} />
                                                {t('chat.autoLabel')}
                                            </span>
                                        )}
                                        <p className="chat-bubble__text">{message.text}</p>
                                        <span className="chat-bubble__meta">
                                            <span className="sg-visually-hidden">
                                                {message.mine
                                                    ? t('chat.you')
                                                    : info?.interlocutor.name ||
                                                      t(`chat.roles.${message.senderRole}`)}
                                            </span>
                                            <time dateTime={message.createdAt}>
                                                {clock(message.createdAt, language)}
                                            </time>
                                            {message.mine &&
                                                (message.id <= peerRead ? (
                                                    <span className="chat-bubble__status is-read">
                                                        <span aria-hidden="true">✓✓</span> {t('chat.read')}
                                                    </span>
                                                ) : (
                                                    <span
                                                        className="chat-bubble__status"
                                                        title={t('chat.sent')}
                                                    >
                                                        <span aria-hidden="true">✓</span>
                                                        <span className="sg-visually-hidden">
                                                            {t('chat.sent')}
                                                        </span>
                                                    </span>
                                                ))}
                                        </span>
                                    </div>
                                </div>
                            </Fragment>
                        ))}
                        {pending.map((item, index) => (
                            <Fragment key={item.clientMessageId}>
                                {!(index
                                    ? sameDay(pending[index - 1].createdAt, item.createdAt)
                                    : messages.length &&
                                      sameDay(messages[messages.length - 1].createdAt, item.createdAt)) && (
                                    <p className="chat-day">
                                        {sameDay(item.createdAt, new Date().toISOString()) ? (
                                            t('chat.today')
                                        ) : (
                                            <DateTime value={item.createdAt} dateOnly />
                                        )}
                                    </p>
                                )}
                                <div
                                    className={`chat-message chat-message--mine chat-message--pending${item.failed ? ' is-failed' : ''}`}
                                    aria-busy={!item.failed}
                                >
                                    <div className="chat-bubble">
                                        <p className="chat-bubble__text">{item.text}</p>
                                        {item.failed ? (
                                            <span className="chat-bubble__error" role="alert">
                                                {t('chat.failed')}: {t(errorKey(item.failed))}
                                                <span className="chat-bubble__actions">
                                                    {!closed &&
                                                        !['chat_closed', 'chat_not_available'].includes(
                                                            item.failed,
                                                        ) && (
                                                            <button
                                                                className="sg-link-btn"
                                                                onClick={() =>
                                                                    void send(item.text, item.clientMessageId)
                                                                }
                                                            >
                                                                {t('chat.retry')}
                                                            </button>
                                                        )}
                                                    <button
                                                        className="sg-link-btn"
                                                        onClick={() =>
                                                            setPending((current) =>
                                                                current.filter(
                                                                    (value) =>
                                                                        value.clientMessageId !==
                                                                        item.clientMessageId,
                                                                ),
                                                            )
                                                        }
                                                    >
                                                        {t('chat.remove')}
                                                    </button>
                                                </span>
                                            </span>
                                        ) : (
                                            <span className="chat-bubble__meta" title={t('chat.sending')}>
                                                <time dateTime={item.createdAt}>
                                                    {clock(item.createdAt, language)}
                                                </time>
                                            </span>
                                        )}
                                    </div>
                                </div>
                            </Fragment>
                        ))}
                        {closed && (
                            <>
                                <p className="chat-closed" role="status" title={t(closedKey)}>
                                    <span>{stateLabel}</span>
                                </p>
                                {completed && info && <Completion info={info} id={id} />}
                            </>
                        )}
                    </>
                )}
            </div>
            {fresh && (
                <button
                    className="chat-fresh sg-btn sg-btn--primary sg-btn--sm"
                    onClick={() => {
                        stick.current = true;
                        setFresh(false);
                        const list = listRef.current;
                        if (list) list.scrollTop = list.scrollHeight;
                    }}
                >
                    {t('chat.newMessages')}
                    <Icon name="chevron-down" size={18} />
                </button>
            )}
            {!closed && info && status === 'ready' && (
                <div className="chat-quick-replies" role="group" aria-label={t('chat.quickLabel')}>
                    {quickReplies.map((reply) => (
                        <button
                            key={reply}
                            type="button"
                            className="chat-outline-button"
                            onClick={() => {
                                setText(reply);
                                inputRef.current?.focus();
                                requestAnimationFrame(resizeInput);
                            }}
                        >
                            {reply}
                        </button>
                    ))}
                </div>
            )}
            <form className="chat-composer" onSubmit={submit}>
                <label className="sg-visually-hidden" htmlFor="chat-input">
                    {t('chat.placeholder')}
                </label>
                <textarea
                    id="chat-input"
                    ref={inputRef}
                    className="sg-input chat-composer__input"
                    rows={1}
                    maxLength={MAX_LENGTH}
                    value={text}
                    placeholder={t('chat.placeholder')}
                    disabled={closed || !info || status !== 'ready'}
                    aria-description={closed ? t(closedKey) : undefined}
                    onChange={(event) => {
                        setText(event.target.value);
                        resizeInput();
                    }}
                    onKeyDown={(event) => {
                        const mobile =
                            document.documentElement.dataset.layout === 'mobile' || choice === 'mobile';
                        if (
                            event.key === 'Enter' &&
                            !event.shiftKey &&
                            !mobile &&
                            !event.nativeEvent.isComposing
                        ) {
                            event.preventDefault();
                            submit();
                        }
                    }}
                />
                <button
                    className="chat-composer__send"
                    type="submit"
                    aria-label={t('chat.send')}
                    disabled={closed || !text.trim() || length > MAX_LENGTH || !info || status !== 'ready'}
                >
                    <Icon name="arrow-right" size={22} />
                </button>
                {length > MAX_LENGTH - 200 && (
                    <span className="chat-composer__counter sg-muted">
                        {t('chat.counter', { count: length, max: MAX_LENGTH })}
                    </span>
                )}
            </form>
        </div>
    );
}
