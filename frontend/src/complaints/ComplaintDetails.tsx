import { PublicId } from '../components/PublicId';
import { useState, useRef, type FormEvent } from 'react';
import { Link } from 'react-router';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import type { Person } from '../types';
import { DateTime, Field, FormError, State } from '../components/ui';
import { Photos } from '../components/Photos';
import { useAdminNotice } from '../admin/common';

export const reasons = ['NO_SHOW', 'AGREEMENT', 'PAYMENT', 'BEHAVIOR', 'OTHER'] as const;
export interface Complaint {
    id: string;
    orderType: string;
    orderId: string;
    orderPublicId: string;
    author: Person;
    subject: Person;
    reason: string;
    description: string;
    status: 'NEW' | 'IN_REVIEW' | 'CLOSED';
    result: 'UPHELD' | 'REJECTED' | null;
    explanation: string | null;
    createdAt: string;
    resolvedAt: string | null;
}
export function ComplaintDetails({ id, admin = false }: { id: string; admin?: boolean }) {
    const { account } = useSession();
    const { t } = useLanguage();
    const path = (admin ? '/api/admin/complaints/' : '/api/complaints/') + id;
    const data = useQuery({
        queryKey: ['complaints', account?.id, path],
        queryFn: ({ signal }) => request<Complaint>(path, { signal }),
    });
    if (data.isPending) return <State />;
    if (data.isError) return <State state="error" retry={() => void data.refetch()} />;
    const c = data.data;
    return (
        <article className="sg-card integration-card complaint-card">
            <h2>{t('complaints.reasons.' + c.reason)}</h2>
            <PublicId
                value={c.orderPublicId}
                href={admin ? `/admin.html?tab=orders&detailType=${c.orderType}&id=${c.orderId}` : undefined}
            />
            <span className="sg-chip">{t('complaints.status.' + c.status)}</span>
            <p>
                <DateTime value={c.createdAt} />
            </p>
            {admin ? (
                <>
                    <Link to={'/admin.html?tab=orders&detailType=' + c.orderType + '&id=' + c.orderId}>
                        {t('complaints.order')} · {t('admin.kinds.' + c.orderType)}
                    </Link>
                    <p>
                        {t('complaints.author')} ·{' '}
                        <Link to={'/admin.html?tab=users&id=' + c.author.id}>{c.author.name}</Link>
                    </p>
                    <p>
                        {t('complaints.subject')} ·{' '}
                        <Link to={'/admin.html?tab=users&id=' + c.subject.id}>{c.subject.name}</Link>
                    </p>
                </>
            ) : (
                <p>
                    {t('admin.kinds.' + c.orderType)} · {c.subject.name}
                </p>
            )}
            <p className="complaint-text">{c.description}</p>
            <Photos ownerType="COMPLAINT" ownerId={id} editable={!admin && c.status === 'NEW'} />
            {c.result && (
                <section>
                    <h3>{t('complaints.results.' + c.result)}</h3>
                    <p className="complaint-text">{c.explanation}</p>
                    {c.resolvedAt && <DateTime value={c.resolvedAt} />}
                </section>
            )}
            {admin && c.status !== 'CLOSED' && <Decision key={id} complaint={c} />}
        </article>
    );
}
function Decision({ complaint }: { complaint: Complaint }) {
    const { t } = useLanguage();
    const cache = useQueryClient();
    const notice = useAdminNotice();
    const [result, setResult] = useState('');
    const [explanation, setExplanation] = useState('');
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    const [error, setError] = useState<unknown>();
    async function change(action: 'review' | 'close') {
        if (lock.current) return;
        lock.current = true;
        setBusy(true);
        setError(undefined);
        try {
            await request('/api/admin/complaints/' + complaint.id + '/' + action, {
                method: 'POST',
                body: action === 'close' ? { result, explanation: explanation.trim() } : undefined,
            });
            await Promise.all([
                cache.invalidateQueries({ queryKey: ['complaints'] }),
                cache.invalidateQueries({ queryKey: ['admin'] }),
            ]);
            notice();
        } catch (e) {
            setError(e);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    function close(e: FormEvent) {
        e.preventDefault();
        if (result && explanation.trim()) void change('close');
    }
    return (
        <div className="sg-form">
            {complaint.status === 'NEW' && (
                <button
                    className="sg-btn sg-btn--outline"
                    disabled={busy}
                    onClick={() => void change('review')}
                >
                    {t('complaints.review')}
                </button>
            )}
            <form className="sg-form" onSubmit={close}>
                <Field id="decision" label="complaints.result">
                    <select
                        id="decision"
                        className="sg-select"
                        required
                        value={result}
                        onChange={(e) => setResult(e.target.value)}
                    >
                        <option value="">{t('common.choose')}</option>
                        {['UPHELD', 'REJECTED'].map((r) => (
                            <option key={r} value={r}>
                                {t('complaints.results.' + r)}
                            </option>
                        ))}
                    </select>
                </Field>
                <Field id="explanation" label="complaints.explanation">
                    <textarea
                        id="explanation"
                        className="sg-textarea"
                        required
                        maxLength={1000}
                        value={explanation}
                        onChange={(e) => setExplanation(e.target.value)}
                    />
                </Field>
                <FormError error={error} />
                <button className="sg-btn sg-btn--primary" disabled={busy || !result || !explanation.trim()}>
                    {t('complaints.close')}
                </button>
            </form>
        </div>
    );
}
