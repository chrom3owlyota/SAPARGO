import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useSearchParams } from 'react-router';
import { query, request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { DateTime, Field, State } from '../components/ui';
import type { Page, Person } from '../types';
import type { AdminAction, UserRow } from './types';
import { ActionRows } from './ActionRows';
import { Pager, ReasonAction, Results, useAdmin } from './common';

interface Review {
    id: string;
    author: Person & { email: string };
    recipient: Person & { email: string };
    rating: number;
    text: string | null;
    createdAt: string;
    status: 'PUBLISHED' | 'HIDDEN';
    hiddenAt: string | null;
    hiddenBy: Person | null;
    hiddenReason: string | null;
    orderType: string | null;
    orderId: string | null;
}

export function AdminReviews() {
    const { t } = useLanguage();
    const [params, setParams] = useSearchParams();
    const id = params.get('id');
    const page = Math.max(0, Number(params.get('page')) || 0);
    const rating = /^[1-5]$/.test(params.get('rating') ?? '') ? params.get('rating')! : '';
    const status = ['PUBLISHED', 'HIDDEN'].includes(params.get('status') ?? '') ? params.get('status')! : '';
    function update(name: string, value: string, label?: string) {
        const next = new URLSearchParams(params);
        next.delete('page');
        next.delete('id');
        value ? next.set(name, value) : next.delete(name);
        if (label !== undefined) value ? next.set(`${name}Label`, label) : next.delete(`${name}Label`);
        setParams(next);
    }
    if (id) {
        const back = new URLSearchParams(params);
        back.delete('id');
        return (
            <>
                <Link className="sg-inline-action" to={`/admin.html?${back}`}>
                    {t('common.back')}
                </Link>
                <ReviewDetails key={id} id={id} />
            </>
        );
    }
    return (
        <section className="admin-settings">
            <div className="sg-card integration-card admin-review-filters">
                {(['authorId', 'recipientId'] as const).map((name) => (
                    <UserFilter
                        key={name}
                        label={`adminReviews.${name}`}
                        id={`review-${name}`}
                        value={params.get(name) || ''}
                        selectedLabel={params.get(`${name}Label`) || ''}
                        onChange={(value, label) => update(name, value, label)}
                    />
                ))}
                <Field id="review-rating" label="reviews.rating">
                    <select
                        id="review-rating"
                        className="sg-select"
                        value={rating}
                        onChange={(event) => update('rating', event.target.value)}
                    >
                        <option value="">{t('admin.all')}</option>
                        {[1, 2, 3, 4, 5].map((value) => (
                            <option key={value} value={value}>
                                {value}
                            </option>
                        ))}
                    </select>
                </Field>
                <Field id="review-status" label="admin.status">
                    <select
                        id="review-status"
                        className="sg-select"
                        value={status}
                        onChange={(event) => update('status', event.target.value)}
                    >
                        <option value="">{t('admin.all')}</option>
                        {['PUBLISHED', 'HIDDEN'].map((value) => (
                            <option key={value} value={value}>
                                {t(`adminReviews.status.${value}`)}
                            </option>
                        ))}
                    </select>
                </Field>
                <button className="sg-btn sg-btn--outline" onClick={() => setParams({ tab: 'reviews' })}>
                    {t('adminSettings.reset')}
                </button>
            </div>
            <ReviewResults
                filters={{
                    authorId: params.get('authorId') || '',
                    recipientId: params.get('recipientId') || '',
                    rating,
                    status,
                }}
                page={page}
            />
        </section>
    );
}

function ReviewResults({ filters, page }: { filters: Record<string, string>; page: number }) {
    const { t } = useLanguage();
    const [params, setParams] = useSearchParams();
    const result = useAdmin<Page<Review>>('reviews', { ...filters, page, size: 20 });
    return (
        <>
            <Results result={result}>
                {(data) =>
                    !data.items.length ? (
                        <State state="empty" />
                    ) : (
                        <div className="integration-list">
                            {data.items.map((item) => {
                                const details = new URLSearchParams(params);
                                details.set('id', item.id);
                                return (
                                    <article className="sg-card integration-card" key={item.id}>
                                        <ReviewContent review={item} />
                                        <Link className="sg-inline-action" to={`/admin.html?${details}`}>
                                            {t('my.open')}
                                        </Link>
                                    </article>
                                );
                            })}
                        </div>
                    )
                }
            </Results>
            <Pager
                page={page}
                data={result.data}
                setPage={(value) => {
                    const next = new URLSearchParams(params);
                    next.set('page', String(value));
                    setParams(next);
                }}
            />
        </>
    );
}

function ReviewContent({ review }: { review: Review }) {
    const { t } = useLanguage();
    return (
        <>
            <h2>
                {review.author.name} → {review.recipient.name}
            </h2>
            <p>
                {t('reviews.score', { rating: review.rating })} · {t(`adminReviews.status.${review.status}`)}
            </p>
            <p className="sg-muted">
                <DateTime value={review.createdAt} />
            </p>
            {review.text && <p className="review-text">{review.text}</p>}
            <p>
                {t('adminReviews.authorId')}:{' '}
                <Link to={`/admin.html?tab=users&id=${review.author.id}`}>{review.author.name}</Link> ·{' '}
                {review.author.email}
            </p>
            <p>
                {t('adminReviews.recipientId')}:{' '}
                <Link to={`/admin.html?tab=users&id=${review.recipient.id}`}>{review.recipient.name}</Link> ·{' '}
                {review.recipient.email}
            </p>
            {review.hiddenAt && (
                <div className="sg-alert">
                    <p>
                        {t('adminReviews.hiddenBy')}: {review.hiddenBy?.name} ·{' '}
                        <DateTime value={review.hiddenAt} />
                    </p>
                    <p>{review.hiddenReason}</p>
                </div>
            )}
        </>
    );
}

function ReviewDetails({ id }: { id: string }) {
    const { t } = useLanguage();
    const client = useQueryClient();
    const result = useAdmin<{ review: Review; adminActions: AdminAction[] }>(`reviews/${id}`);
    return (
        <Results result={result}>
            {({ review, adminActions }) => (
                <section className="sg-card integration-card">
                    <ReviewContent review={review} />
                    {review.orderId && review.orderType && (
                        <Link
                            className="sg-inline-action"
                            to={`/admin.html?tab=orders&type=${review.orderType}&id=${review.orderId}`}
                        >
                            {t('adminReviews.order')}
                        </Link>
                    )}
                    {review.status === 'PUBLISHED' && (
                        <ReasonAction
                            label="adminReviews.hide"
                            path={`/api/admin/reviews/${id}/hide`}
                            target={`${review.author.name} → ${review.recipient.name}`}
                            onSuccess={async () => {
                                await Promise.all(
                                    [
                                        'reviews',
                                        'rating',
                                        'public-profile',
                                        'review-state',
                                        'notifications',
                                        'notification-count',
                                    ].map((key) => client.invalidateQueries({ queryKey: [key] })),
                                );
                            }}
                        >
                            <p>{t('adminReviews.hideHint')}</p>
                        </ReasonAction>
                    )}
                    <h3>{t('admin.tabs.actions')}</h3>
                    {!adminActions.length ? (
                        <p className="sg-muted">{t('adminReviews.noActions')}</p>
                    ) : (
                        <ActionRows items={adminActions} />
                    )}
                </section>
            )}
        </Results>
    );
}

function UserFilter({
    label,
    id,
    value,
    selectedLabel,
    onChange,
}: {
    label: string;
    id: string;
    value: string;
    selectedLabel: string;
    onChange: (id: string, label: string) => void;
}) {
    const { t } = useLanguage();
    const { account } = useSession();
    const [search, setSearch] = useState('');
    const result = useQuery({
        queryKey: ['admin-user-filter', account?.id, search],
        enabled: !value && search.trim().length >= 2,
        queryFn: ({ signal }) =>
            request<Page<UserRow>>(query('/api/admin/users', { q: search.trim(), size: 20 }), { signal }),
    });
    return (
        <Field id={id} label={label}>
            {value ? (
                <div className="integration-row">
                    <span>{selectedLabel || t('adminReviews.selectedUser')}</span>
                    <button
                        type="button"
                        className="sg-btn sg-btn--outline"
                        onClick={() => {
                            setSearch('');
                            onChange('', '');
                        }}
                    >
                        {t('adminSettings.reset')}
                    </button>
                </div>
            ) : (
                <>
                    <input
                        id={id}
                        className="sg-input"
                        type="search"
                        maxLength={100}
                        value={search}
                        placeholder={t('adminReviews.userSearch')}
                        onChange={(event) => setSearch(event.target.value)}
                    />
                    {search.trim().length >= 2 &&
                        (result.isPending ? (
                            <State />
                        ) : result.isError ? (
                            <State state="error" retry={() => void result.refetch()} />
                        ) : (
                            <div className="admin-user-options">
                                {!result.data.items.length ? (
                                    <p>{t('states.emptyTitle')}</p>
                                ) : (
                                    result.data.items.map((user) => (
                                        <button
                                            type="button"
                                            key={user.id}
                                            className="sg-btn sg-btn--outline"
                                            onClick={() => onChange(user.id, `${user.name} (${user.email})`)}
                                        >
                                            {user.name} · {user.email}
                                        </button>
                                    ))
                                )}
                            </div>
                        ))}
                </>
            )}
        </Field>
    );
}
