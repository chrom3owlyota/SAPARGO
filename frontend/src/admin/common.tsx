import {
    createContext,
    useCallback,
    useContext,
    useEffect,
    useRef,
    useState,
    type FormEvent,
    type ReactNode,
} from 'react';
import { useLocation, useSearchParams } from 'react-router';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, query, request } from '../api';
import { useSession } from '../session';
import { useLanguage, hasTranslation } from '../i18n';
import type { Page } from '../types';
import { Field, FormError, Modal, State } from '../components/ui';
import { BackButton } from '../components/Back';

export const PAGE_SIZES = [10, 20, 50];
export const DEFAULT_PAGE_SIZE = 20;
const MAX_PAGE = 100000;

export function readPaging(params: URLSearchParams, prefix = '') {
    const requestedPage = Number(params.get(`${prefix}page`));
    const requestedSize = Number(params.get(`${prefix}size`));
    return {
        page:
            Number.isSafeInteger(requestedPage) && requestedPage > 0 ? Math.min(requestedPage, MAX_PAGE) : 0,
        size: PAGE_SIZES.includes(requestedSize) ? requestedSize : DEFAULT_PAGE_SIZE,
    };
}

export function useListParams(prefix = '', reset: string[] = []) {
    const [params, setParams] = useSearchParams();
    const location = useLocation();
    const { page, size } = readPaging(params, prefix);
    function change(apply: (next: URLSearchParams) => void) {
        const next = new URLSearchParams(params);
        apply(next);
        setParams(next, { replace: location.pathname === '/admin.html', state: location.state });
    }
    function updateMany(values: Record<string, string>) {
        change((next) => {
            next.delete(`${prefix}page`);
            reset.forEach((key) => next.delete(key));
            for (const [key, value] of Object.entries(values)) {
                if (value) next.set(key, value);
                else next.delete(key);
            }
        });
    }
    return {
        params,
        page,
        size,
        setPage: (value: number) =>
            change((next) => {
                reset.forEach((key) => next.delete(key));
                value ? next.set(`${prefix}page`, String(value)) : next.delete(`${prefix}page`);
            }),
        setSize: (value: number) =>
            change((next) => {
                next.delete(`${prefix}page`);
                reset.forEach((key) => next.delete(key));
                value === DEFAULT_PAGE_SIZE
                    ? next.delete(`${prefix}size`)
                    : next.set(`${prefix}size`, String(value));
            }),
        updateMany,
        update: (name: string, value: string) => updateMany({ [name]: value }),
    };
}

export function withoutKeys(params: URLSearchParams, keys: string[]) {
    const next = new URLSearchParams(params);
    keys.forEach((key) => next.delete(key));
    return next;
}

const DraftContext = createContext<Map<string, string> | null>(null);
export function useAdminDraft(key: string): [string, (value: string) => void] {
    const store = useContext(DraftContext);
    const [value, setValue] = useState(() => store?.get(key) || '');
    return [
        value,
        (next) => {
            if (next) store?.set(key, next);
            else store?.delete(key);
            setValue(next);
        },
    ];
}

const NoticeContext = createContext<(message: string) => void>(() => {});

export function AdminNoticeProvider({ children }: { children: ReactNode }) {
    const drafts = useRef(new Map<string, string>());
    const [message, setMessage] = useState('');
    useEffect(() => {
        if (!message) return;
        const timer = window.setTimeout(() => setMessage(''), 6000);
        return () => window.clearTimeout(timer);
    }, [message]);
    return (
        <NoticeContext.Provider value={setMessage}>
            <DraftContext.Provider value={drafts.current}>
                <div className="admin-notice" role="status" aria-live="polite">
                    {message && <p className="sg-alert sg-alert--success">{message}</p>}
                </div>
                {children}
            </DraftContext.Provider>
        </NoticeContext.Provider>
    );
}

export function useAdminNotice() {
    const { t } = useLanguage();
    const show = useContext(NoticeContext);
    return useCallback((message?: string) => show(message || t('admin.actionDone')), [show, t]);
}

export function AdminStatus({ value }: { value: string }) {
    const { t } = useLanguage();
    return (
        <span className="sg-chip" data-status={value}>
            {t(
                hasTranslation(`moderation.statuses.${value}`)
                    ? `moderation.statuses.${value}`
                    : `status.offer.${value}`,
            )}
        </span>
    );
}
export function useAdmin<T>(
    path: string,
    params: Record<string, string | number | undefined> = {},
    refreshAfter?: (data: T) => number | false,
) {
    const { account } = useSession();
    return useQuery({
        queryKey: ['admin', account?.id, path, params],
        queryFn: ({ signal }) => request<T>(query(`/api/admin/${path}`, params), { signal }),
        refetchInterval: ({ state }) =>
            refreshAfter && state.data !== undefined ? refreshAfter(state.data) : false,
        refetchIntervalInBackground: Boolean(refreshAfter),
    });
}
export function Results<T>({
    result,
    children,
}: {
    result: ReturnType<typeof useAdmin<T>>;
    children: (data: T) => ReactNode;
}) {
    return result.isPending ? (
        <State />
    ) : result.isError ? (
        <ErrorState error={result.error} retry={() => void result.refetch()} />
    ) : (
        children(result.data)
    );
}
export function ErrorState({ error, retry }: { error: unknown; retry: () => void }) {
    if (error instanceof ApiError && error.status === 403) {
        return <State state="error" title="admin.forbiddenTitle" text="admin.forbiddenText" />;
    }
    if (error instanceof ApiError && error.status === 401) {
        return <State state="error" title="admin.sessionTitle" text="admin.sessionText" />;
    }
    return <State state="error" retry={retry} />;
}
export function ListEmpty({
    data,
    filtered,
    title = 'admin.emptyTitle',
    onFirstPage,
}: {
    data: Page<unknown>;
    filtered: boolean;
    title?: string;
    onFirstPage: () => void;
}) {
    const { t } = useLanguage();
    if (data.totalElements > 0) {
        return (
            <State state="empty" title="admin.pageEmptyTitle" text="admin.pageEmptyText">
                <button type="button" className="sg-btn sg-btn--outline" onClick={onFirstPage}>
                    {t('admin.firstPage')}
                </button>
            </State>
        );
    }
    return filtered ? (
        <State state="empty" title="admin.noResultsTitle" text="admin.noResultsText" />
    ) : (
        <State state="empty" title={title} />
    );
}
export function Pager({
    page,
    data,
    setPage,
    setSize,
    id = 'page-size',
}: {
    page: number;
    data?: Page<unknown>;
    setPage: (page: number) => void;
    setSize?: (size: number) => void;
    id?: string;
}) {
    const { t } = useLanguage();
    if (!data || !data.totalElements || (!setSize && data.totalElements <= data.size)) return null;
    const pages = Math.max(1, Math.ceil(data.totalElements / data.size));
    return (
        <div className="integration-row admin-pager">
            <span className="sg-muted">{t('admin.total', { count: data.totalElements })}</span>
            {data.totalElements > data.size && (
                <div className="admin-pager__pages">
                    <BackButton
                        className="sg-btn sg-btn--outline"
                        disabled={!page}
                        onClick={() => setPage(page - 1)}
                    />
                    <span>
                        {Math.min(page + 1, pages)} / {pages}
                    </span>
                    <button
                        type="button"
                        className="sg-btn sg-btn--outline"
                        disabled={(page + 1) * data.size >= data.totalElements}
                        onClick={() => setPage(page + 1)}
                    >
                        {t('admin.next')}
                    </button>
                </div>
            )}
            {setSize && (
                <div className="admin-pager__size" role="group" aria-labelledby={id}>
                    <span id={id}>{t('admin.pageSize')}</span>
                    {PAGE_SIZES.map((value) => (
                        <button
                            key={value}
                            type="button"
                            aria-pressed={data.size === value}
                            onClick={() => {
                                if (value !== data.size) setSize(value);
                            }}
                        >
                            {value}
                        </button>
                    ))}
                </div>
            )}
        </div>
    );
}
export function ReasonAction({
    label,
    path,
    target,
    children,
    onSuccess,
}: {
    label: string;
    path: string;
    target: string;
    children?: ReactNode;
    onSuccess?: () => Promise<void>;
}) {
    const { t } = useLanguage();
    const client = useQueryClient();
    const notice = useAdminNotice();
    const [open, setOpen] = useState(false);
    const [reason, setReason] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const lock = useRef(false);
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current || !reason.trim()) return;
        lock.current = true;
        setBusy(true);
        setError(undefined);
        try {
            await request(path, { method: 'POST', body: { reason: reason.trim() } });
            await client.invalidateQueries({ queryKey: ['admin'] });
            await onSuccess?.();
            setOpen(false);
            setReason('');
            notice();
        } catch (caught) {
            setError(caught);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <>
            <button
                className="sg-btn sg-btn--outline"
                onClick={() => {
                    setError(undefined);
                    setOpen(true);
                }}
            >
                {t(label)}
            </button>
            {open && (
                <Modal
                    title={label}
                    dismissible={!busy}
                    onClose={() => {
                        if (!busy) setOpen(false);
                    }}
                >
                    <form className="sg-form" onSubmit={submit}>
                        <p>{target}</p>
                        {children}
                        <Field id="admin-reason" label="moderation.reason">
                            <textarea
                                id="admin-reason"
                                className="sg-textarea"
                                required
                                maxLength={1000}
                                value={reason}
                                onChange={(event) => setReason(event.target.value)}
                            />
                        </Field>
                        <FormError error={error} />
                        <button
                            type="submit"
                            className="sg-btn sg-btn--primary"
                            disabled={busy || !reason.trim()}
                        >
                            {t(label)}
                        </button>
                    </form>
                </Modal>
            )}
        </>
    );
}
