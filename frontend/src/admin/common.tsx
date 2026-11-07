import { useRef, useState, type FormEvent, type ReactNode } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { query, request } from '../api';
import { useSession } from '../session';
import { useLanguage, hasTranslation } from '../i18n';
import type { Page } from '../types';
import { Field, FormError, Modal, State } from '../components/ui';

export function AdminStatus({ value }: { value: string }) {
    const { t } = useLanguage();
    return (
        <span className="sg-chip">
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
        <State state="error" retry={() => void result.refetch()} />
    ) : (
        children(result.data)
    );
}
export function Pager({
    page,
    data,
    setPage,
}: {
    page: number;
    data?: Page<unknown>;
    setPage: (page: number) => void;
}) {
    const { t } = useLanguage();
    return data && data.totalElements > data.size ? (
        <div className="integration-row">
            <button className="sg-btn sg-btn--outline" disabled={!page} onClick={() => setPage(page - 1)}>
                {t('common.back')}
            </button>
            <span>
                {page + 1} / {Math.ceil(data.totalElements / data.size)}
            </span>
            <button
                className="sg-btn sg-btn--outline"
                disabled={(page + 1) * data.size >= data.totalElements}
                onClick={() => setPage(page + 1)}
            >
                {t('admin.next')}
            </button>
        </div>
    ) : null;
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
                        <button className="sg-btn sg-btn--primary" disabled={busy || !reason.trim()}>
                            {t(label)}
                        </button>
                    </form>
                </Modal>
            )}
        </>
    );
}
