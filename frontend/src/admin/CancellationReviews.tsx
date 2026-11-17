import { useRef, useState, type FormEvent } from 'react';

import { useQueryClient } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { DateTime, Field, FormError } from '../components/ui';
import type { Page } from '../types';
import type {
    CancellationReviewDetail,
    CancellationReviewRow,
    CancellationRow,
    UserCancellationStats,
} from './types';
import { ListEmpty, Pager, ReasonAction, Results, useAdmin, useAdminNotice, useListParams } from './common';

import { FilterTabs, RecordWorkspace, AdminLink } from './Workspace';
const statuses = ['OPEN', 'CLOSED'] as const;
const decisions = ['NO_ACTION', 'RESTRICT', 'BLOCK'] as const;

export function CancellationReviews() {
    const { t } = useLanguage();
    const { params, page, size, setPage, setSize, update } = useListParams('', ['id']);
    const status = statuses.find((v) => v === params.get('status')) || '';
    const result = useAdmin<Page<CancellationReviewRow>>('cancellation-reviews', { status, page, size });
    return (
        <RecordWorkspace
            tab="cancellations"
            items={result.data?.items}
            filters={
                <FilterTabs
                    label={t('admin.status')}
                    value={status}
                    onChange={(v) => update('status', v)}
                    options={[
                        ['', t('admin.all')],
                        ...statuses.map((v) => [v, t('cancellations.statuses.' + v)] as const),
                    ]}
                />
            }
            row={(r) => ({
                id: r.id,
                title: r.user.name,
                meta: t('cancellations.counts', {
                    cancelled: r.cancelledOrders,
                    agreed: r.agreedOrders,
                    share: r.sharePercent,
                }),
                value: t('cancellations.statuses.' + r.status),
                icon: 'history',
            })}
            detail={(id) => <ReviewDetails id={id} />}
            listState={
                <Results result={result}>
                    {(data) => (
                        <ListEmpty
                            data={data}
                            filtered={!!status}
                            title="cancellations.empty"
                            onFirstPage={() => setPage(0)}
                        />
                    )}
                </Results>
            }
            footer={<Pager data={result.data} page={page} setPage={setPage} setSize={setSize} />}
        />
    );
}

function ReviewSummary({ review }: { review: CancellationReviewRow }) {
    const { t } = useLanguage();
    return (
        <>
            <div className="integration-row">
                <h2>
                    <AdminLink to={`/admin.html?tab=users&id=${review.user.id}`}>
                        {review.user.name}
                    </AdminLink>
                </h2>
                <span className="sg-chip">{t(`cancellations.statuses.${review.status}`)}</span>
            </div>
            <p>
                {review.user.email} · {review.user.phone || t('admin.noPhone')}
            </p>
            <p>
                {t('cancellations.role')}: {t(`admin.roles.${review.role}`)}
            </p>
            <p>
                {t('cancellations.counts', {
                    cancelled: review.cancelledOrders,
                    agreed: review.agreedOrders,
                    share: review.sharePercent,
                })}
            </p>
            <p className="sg-muted">
                {t('cancellations.period')}: <DateTime value={review.periodFrom} numeric /> —{' '}
                <DateTime value={review.periodTo} numeric />
            </p>
            {review.decision && <Decision review={review} />}
        </>
    );
}

function Decision({ review }: { review: CancellationReviewRow }) {
    const { t } = useLanguage();
    return (
        <div className="sg-alert">
            <p>
                <strong>{t(`cancellations.decisions.${review.decision}`)}</strong>
                {review.decidedBy && ` · ${review.decidedBy.name}`}
                {review.decidedAt && (
                    <>
                        {' · '}
                        <DateTime value={review.decidedAt} />
                    </>
                )}
            </p>
            {review.decisionReason && <p>{review.decisionReason}</p>}
        </div>
    );
}

function ReviewDetails({ id }: { id: string }) {
    const { t } = useLanguage();
    const result = useAdmin<CancellationReviewDetail>(`cancellation-reviews/${encodeURIComponent(id)}`);
    return (
        <Results result={result}>
            {({ review, rules, cancellations, previousReviews, activeRestrictions }) => (
                <div className="integration-list">
                    <section className="sg-card integration-card">
                        <ReviewSummary review={review} />
                        <p className="sg-hint">
                            {t('cancellations.rules', {
                                days: rules.periodDays,
                                count: rules.countThreshold,
                                share: rules.sharePercent,
                                orders: rules.shareMinOrders,
                            })}
                        </p>
                    </section>
                    {review.status === 'OPEN' && (
                        <section className="sg-card integration-card">
                            <DecisionForm review={review} />
                        </section>
                    )}
                    <section className="sg-card integration-card">
                        <h2>{t('cancellations.orders')}</h2>
                        {!cancellations.length ? (
                            <p className="sg-muted">{t('cancellations.noOrders')}</p>
                        ) : (
                            cancellations.map((entry) => (
                                <CancellationEntry
                                    key={entry.id}
                                    entry={entry}
                                    editable={review.status === 'OPEN'}
                                    owner={review.user.name}
                                />
                            ))
                        )}
                    </section>
                    <section className="sg-card integration-card">
                        <h2>{t('moderation.history')}</h2>
                        {!activeRestrictions.length ? (
                            <p className="sg-muted">{t('moderation.none')}</p>
                        ) : (
                            activeRestrictions.map((entry) => (
                                <article className="admin-history" key={entry.id}>
                                    <strong>{t(`moderation.types.${entry.type}`)}</strong>
                                    <p>{entry.reason}</p>
                                    <p>
                                        {entry.endsAt ? (
                                            <DateTime value={entry.endsAt} />
                                        ) : (
                                            t('moderation.permanent')
                                        )}
                                    </p>
                                </article>
                            ))
                        )}
                    </section>
                    <section className="sg-card integration-card">
                        <h2>{t('cancellations.previous')}</h2>
                        {!previousReviews.length ? (
                            <p className="sg-muted">{t('cancellations.noPrevious')}</p>
                        ) : (
                            previousReviews.map((entry) => (
                                <article className="admin-history" key={entry.id}>
                                    <p>
                                        {t(`admin.roles.${entry.role}`)} ·{' '}
                                        {t('cancellations.counts', {
                                            cancelled: entry.cancelledOrders,
                                            agreed: entry.agreedOrders,
                                            share: entry.sharePercent,
                                        })}
                                    </p>
                                    <Decision review={entry} />
                                </article>
                            ))
                        )}
                    </section>
                </div>
            )}
        </Results>
    );
}

function CancellationEntry({
    entry,
    editable,
    owner,
}: {
    entry: CancellationRow;
    editable: boolean;
    owner: string;
}) {
    const { t } = useLanguage();
    return (
        <article className="admin-history">
            <div className="integration-row">
                <strong>{t(`admin.kinds.${entry.orderType}`)}</strong>
                {entry.excused && <span className="sg-chip">{t('cancellations.excused')}</span>}
            </div>
            <p>
                <DateTime value={entry.cancelledAt} /> ·{' '}
                {t(`cancellations.reasons.${entry.reason || 'PARTICIPANT_CANCELLED'}`)}
            </p>
            {entry.excused && (
                <p>
                    {entry.excusedBy?.name}: {entry.excusedReason}
                </p>
            )}
            <div className="integration-row">
                <AdminLink to={`/admin.html?tab=orders&detailType=${entry.orderType}&id=${entry.orderId}`}>
                    {t('cancellations.openOrder')}
                </AdminLink>
                {editable && !entry.excused && (
                    <ReasonAction
                        label="cancellations.excuse"
                        target={`${owner}: ${t(`admin.kinds.${entry.orderType}`)}`}
                        path={`/api/admin/cancellations/${entry.id}/excuse`}
                    >
                        <p>{t('cancellations.excuseHint')}</p>
                    </ReasonAction>
                )}
            </div>
        </article>
    );
}

function DecisionForm({ review }: { review: CancellationReviewRow }) {
    const { t } = useLanguage();
    const client = useQueryClient();
    const notice = useAdminNotice();
    const [decision, setDecision] = useState<(typeof decisions)[number]>('NO_ACTION');
    const [reason, setReason] = useState('');
    const [permanent, setPermanent] = useState(false);
    const [until, setUntil] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const [errors, setErrors] = useState<Record<string, string>>({});
    const lock = useRef(false);
    const restricting = decision !== 'NO_ACTION';
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current) return;
        setError(undefined);
        setErrors({});
        const endsAt = restricting && !permanent ? `${until}:00+06:00` : null;
        const fieldErrors: Record<string, string> = {};
        if (!reason.trim()) fieldErrors.reason = 'required';
        if (restricting && !permanent) {
            if (!until) fieldErrors.endsAt = 'required';
            else if (!Number.isFinite(Date.parse(endsAt!)) || Date.parse(endsAt!) <= Date.now())
                fieldErrors.endsAt = 'must_be_future';
        }
        if (Object.keys(fieldErrors).length) {
            setErrors(fieldErrors);
            setError(new ApiError(400, 'validation_failed', fieldErrors));
            return;
        }
        lock.current = true;
        setBusy(true);
        try {
            await request(`/api/admin/cancellation-reviews/${review.id}/decision`, {
                method: 'POST',
                body: { decision, reason: reason.trim(), permanent: restricting && permanent, endsAt },
            });
            await client.invalidateQueries({ queryKey: ['admin'] });
            setReason('');
            notice();
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError) setErrors(caught.fieldErrors);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <form className="sg-form admin-decision" onSubmit={submit}>
            <h2>{t('cancellations.decide')}</h2>
            <Field id="cancellation-decision" label="cancellations.decision">
                <select
                    id="cancellation-decision"
                    className="sg-select"
                    value={decision}
                    onChange={(event) => setDecision(event.target.value as (typeof decisions)[number])}
                >
                    {decisions.map((value) => (
                        <option key={value} value={value}>
                            {t(`cancellations.decisions.${value}`)}
                        </option>
                    ))}
                </select>
            </Field>
            <p className="sg-hint">{t(`cancellations.decisionHints.${decision}`)}</p>
            {restricting && (
                <>
                    <label className="sg-check">
                        <input
                            type="checkbox"
                            checked={permanent}
                            onChange={(event) => setPermanent(event.target.checked)}
                        />
                        <span>{t('moderation.permanent')}</span>
                    </label>
                    {!permanent && (
                        <Field
                            id="cancellation-until"
                            name="endsAt"
                            label="moderation.until"
                            error={errors.endsAt}
                        >
                            <input
                                id="cancellation-until"
                                className="sg-input"
                                type="datetime-local"
                                value={until}
                                onChange={(event) => setUntil(event.target.value)}
                            />
                        </Field>
                    )}
                </>
            )}
            <Field id="cancellation-reason" name="reason" label="cancellations.reason" error={errors.reason}>
                <textarea
                    id="cancellation-reason"
                    className="sg-textarea"
                    maxLength={1000}
                    value={reason}
                    onChange={(event) => setReason(event.target.value)}
                />
            </Field>
            <FormError error={error} fieldErrors={errors} />
            <button className="sg-btn sg-btn--primary" disabled={busy} aria-busy={busy}>
                {t('cancellations.submit')}
            </button>
        </form>
    );
}

export function UserCancellations({ id }: { id: string }) {
    const { t } = useLanguage();
    const result = useAdmin<UserCancellationStats>(`users/${encodeURIComponent(id)}/cancellations`);
    return (
        <section className="sg-card integration-card">
            <h2>{t('cancellations.characteristic')}</h2>
            <Results result={result}>
                {(data) => (
                    <>
                        <p className="sg-muted">
                            {t('cancellations.lastDays', { days: data.rules.periodDays })}
                        </p>
                        <dl className="details-info">
                            {data.roles.map((entry) => (
                                <div className="details-info__row" key={entry.role}>
                                    <dt>{t(`admin.roles.${entry.role}`)}</dt>
                                    <dd>
                                        {t('cancellations.counts', {
                                            cancelled: entry.cancelledOrders,
                                            agreed: entry.agreedOrders,
                                            share: entry.sharePercent,
                                        })}
                                        {entry.thresholdExceeded && (
                                            <span className="sg-chip">{t('cancellations.exceeded')}</span>
                                        )}
                                    </dd>
                                </div>
                            ))}
                        </dl>
                        {data.openReviewId && (
                            <AdminLink
                                className="sg-inline-action"
                                to={`/admin.html?tab=cancellations&id=${data.openReviewId}`}
                            >
                                {t('cancellations.openReview')}
                            </AdminLink>
                        )}
                        <p className="sg-hint">{t('cancellations.ratingHint')}</p>
                    </>
                )}
            </Results>
        </section>
    );
}
