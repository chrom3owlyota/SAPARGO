import { RecordHeading } from '../admin/RecordHeading';
import { PublicId } from '../components/PublicId';
import { useState, useRef } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import type { Person } from '../types';
import { DateTime, Field, FormError, Icon, Modal, State } from '../components/ui';
import { Photos, usePhotos, type Photo } from '../components/Photos';
import { AdminLink } from '../admin/Workspace';
import { ErrorState, useAdminDraft, useAdminNotice } from '../admin/common';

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
    if (data.isError) return <ErrorState error={data.error} retry={() => void data.refetch()} />;
    const c = data.data;
    const result = c.result && (
        <section className="aw-block">
            <h3>{t('complaints.results.' + c.result)}</h3>
            <p className="complaint-text">{c.explanation}</p>
            {c.resolvedAt && <DateTime value={c.resolvedAt} />}
        </section>
    );
    if (admin) {
        const orderUrl = '/admin.html?tab=orders&detailType=' + c.orderType + '&id=' + c.orderId;
        return (
            <article className="sg-card integration-card complaint-card">
                <RecordHeading
                    kind="complaints"
                    icon="warning"
                    reference={'ID ' + c.id}
                    title={t('complaints.reasons.' + c.reason)}
                    status={
                        <span className="sg-chip" data-status={c.status}>
                            {t('complaints.status.' + c.status)}
                        </span>
                    }
                />
                <small>
                    <DateTime value={c.createdAt} />
                </small>
                <h3 className="aw-block">{t('admin.participants')}</h3>
                <dl className="aw-fields">
                    {(
                        [
                            [t('complaints.author'), c.author],
                            [t('complaints.subject'), c.subject],
                        ] as const
                    ).map(([label, person]) => (
                        <div key={person.id}>
                            <dt>{label}</dt>
                            <dd>
                                <AdminLink to={'/admin.html?tab=users&id=' + person.id}>
                                    {person.name}
                                </AdminLink>
                            </dd>
                        </div>
                    ))}
                    <div>
                        <dt>{t('complaints.order')}</dt>
                        <dd>
                            <PublicId value={c.orderPublicId} href={orderUrl} linkComponent={AdminLink} />
                        </dd>
                    </div>
                </dl>
                <h3 className="aw-block">{t('complaints.description')}</h3>
                <p className="complaint-text">{c.description}</p>
                <ComplaintPhotos id={id} />
                {result}
                {c.status !== 'CLOSED' && <Decision key={id} complaint={c} />}
            </article>
        );
    }
    return (
        <article className="sg-card integration-card complaint-card">
            <h2>{t('complaints.reasons.' + c.reason)}</h2>
            <PublicId value={c.orderPublicId} />
            <span className="sg-chip" data-status={c.status}>
                {t('complaints.status.' + c.status)}
            </span>
            <p>
                <DateTime value={c.createdAt} />
            </p>
            <p>
                {t('admin.kinds.' + c.orderType)} · {c.subject.name}
            </p>
            <p className="complaint-text">{c.description}</p>
            <Photos ownerType="COMPLAINT" ownerId={id} editable={c.status === 'NEW'} />
            {result}
        </article>
    );
}
function ComplaintPhotos({ id }: { id: string }) {
    const { t } = useLanguage();
    const photos = usePhotos('COMPLAINT', id);
    const [view, setView] = useState<Photo | null>(null);
    if (photos.isPending) return <State />;
    if (photos.isError) return <ErrorState error={photos.error} retry={() => void photos.refetch()} />;
    if (!photos.data.length) return null;
    return (
        <div className="aw-photos">
            {photos.data.map((photo, index) => (
                <button
                    type="button"
                    key={photo.id}
                    onClick={() => setView(photo)}
                    aria-label={t('photos.image') + ' ' + (index + 1)}
                >
                    <img src={photo.url} alt="" loading="lazy" />
                    <Icon name="eye" size={16} />
                </button>
            ))}
            {view && (
                <Modal title="photos.title" onClose={() => setView(null)}>
                    <img className="aw-photo-full" src={view.url} alt={t('photos.image')} />
                </Modal>
            )}
        </div>
    );
}
function Decision({ complaint }: { complaint: Complaint }) {
    const { t } = useLanguage();
    const cache = useQueryClient();
    const notice = useAdminNotice();
    const [explanation, setExplanation] = useAdminDraft('complaint:' + complaint.id);
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    const [error, setError] = useState<unknown>();
    async function change(action: 'review' | 'close', result?: 'UPHELD' | 'REJECTED') {
        if (lock.current || (action === 'close' && (!result || !explanation.trim()))) return;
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
            if (action === 'close') setExplanation('');
            notice();
        } catch (e) {
            setError(e);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <section className="sg-form aw-block">
            {complaint.status === 'NEW' && (
                <button
                    type="button"
                    className="sg-btn sg-btn--outline"
                    disabled={busy}
                    onClick={() => void change('review')}
                >
                    {t('complaints.review')}
                </button>
            )}
            <h3>{t('adminWorkspace.decision')}</h3>
            <Field id="explanation" label="complaints.explanation">
                <textarea
                    id="explanation"
                    className="sg-textarea"
                    required
                    maxLength={1000}
                    disabled={busy}
                    value={explanation}
                    onChange={(e) => setExplanation(e.target.value)}
                />
            </Field>
            <FormError error={error} />
            <div className="integration-row">
                {(['UPHELD', 'REJECTED'] as const).map((result) => (
                    <button
                        key={result}
                        type="button"
                        className={'sg-btn sg-btn--' + (result === 'UPHELD' ? 'primary' : 'outline')}
                        disabled={busy || !explanation.trim()}
                        onClick={() => void change('close', result)}
                    >
                        {t(result === 'UPHELD' ? 'adminWorkspace.uphold' : 'adminWorkspace.reject')}
                    </button>
                ))}
            </div>
        </section>
    );
}
