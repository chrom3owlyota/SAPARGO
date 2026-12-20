import { useRef, useState, type FormEvent } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import type { Page, Person, Review } from '../types';
import { DateTime, Field, FormError, State } from './ui';
import { BackButton } from './Back';

const paths: Record<string, string> = {
    passenger: 'passenger-requests',
    parcel: 'parcel-requests',
    cargo: 'cargo-requests',
    parcelOrder: 'parcel-orders',
    ride: 'ride-requests',
    freeTransportRequest: 'free-transport-requests',
};
export function OrderReview({ type, id, recipient }: { type: string; id: string; recipient: Person }) {
    const result = useQuery({
        queryKey: ['review-state', type, id],
        enabled: !!paths[type],
        queryFn: ({ signal }) =>
            request<{ canReview: boolean; myReview: Review | null }>(`/api/${paths[type]}/${id}/review`, {
                signal,
            }),
    });
    if (result.isPending) return <State />;
    if (result.isError) return <State state="error" retry={() => void result.refetch()} />;
    return <ReviewEditor type={type} id={id} state={result.data} recipient={recipient} />;
}
export function ReviewEditor({
    type,
    id,
    state,
    recipient,
}: {
    type: string;
    id: string;
    state: { canReview?: boolean; myReview?: Review | null };
    recipient: Person;
}) {
    const { t } = useLanguage();
    const client = useQueryClient();
    const [open, setOpen] = useState(false);
    const lock = useRef(false);
    const [rating, setRating] = useState('');
    const [text, setText] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const [invalid, setInvalid] = useState('');
    const [review, setReview] = useState(state.myReview);
    if (!paths[type]) return null;
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current) return;
        if (!rating) {
            setInvalid('required');
            return;
        }
        lock.current = true;
        setBusy(true);
        setError(undefined);
        setInvalid('');
        const path = `/api/${paths[type]}/${id}`;
        try {
            setReview(
                await request<Review>(`${path}/reviews`, {
                    method: 'POST',
                    body: { rating: Number(rating), text },
                }),
            );
            await Promise.all(
                ['public-profile', 'rating', 'reviews', 'orders', 'review-state'].map((key) =>
                    client.invalidateQueries({ queryKey: [key] }),
                ),
            );
        } catch (caught) {
            if (caught instanceof ApiError && caught.code === 'review_exists') {
                try {
                    const existing = await request<{ myReview: Review }>(`${path}/review`);
                    setReview(existing.myReview);
                } catch (loadError) {
                    setError(loadError);
                }
            } else setError(caught);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    const current = review || state.myReview;
    if (current)
        return (
            <div className="review-widget">
                <p className="review-own">{t('reviews.yourRating', { rating: current.rating })}</p>
                {current.text && <p className="review-text">{current.text}</p>}
            </div>
        );
    if (!state.canReview) return null;
    return (
        <div className="review-widget">
            {!open ? (
                <button className="sg-btn sg-btn--outline sg-btn--sm" onClick={() => setOpen(true)}>
                    {t('reviews.leave')}
                </button>
            ) : (
                <form className="sg-form review-form" onSubmit={submit} noValidate>
                    <p className="review-recipient">{t('reviews.about', { name: recipient.name })}</p>
                    <FormError error={error} />
                    <Field id={`review-${id}-rating`} name="rating" label="reviews.rating" error={invalid}>
                        <select
                            className="sg-select"
                            id={`review-${id}-rating`}
                            value={rating}
                            onChange={(event) => setRating(event.target.value)}
                        >
                            <option value="">{t('reviews.chooseRating')}</option>
                            {[1, 2, 3, 4, 5].map((value) => (
                                <option key={value}>{value}</option>
                            ))}
                        </select>
                    </Field>
                    <Field id={`review-${id}-text`} label="reviews.text">
                        <textarea
                            className="sg-textarea"
                            id={`review-${id}-text`}
                            value={text}
                            maxLength={1000}
                            onChange={(event) => setText(event.target.value)}
                        />
                    </Field>
                    <button type="submit" className="sg-btn sg-btn--primary" disabled={busy}>
                        {t('reviews.send')}
                    </button>
                </form>
            )}
        </div>
    );
}
export function ReviewList({ userId }: { userId: string }) {
    const { t } = useLanguage();
    const [page, setPage] = useState(0);
    const reviews = useQuery({
        queryKey: ['reviews', userId, page],
        queryFn: ({ signal }) =>
            request<Page<Review> & { rating: { average: number | null; count: number } }>(
                `/api/users/${userId}/reviews?page=${page}&size=10`,
                { signal },
            ),
    });
    if (reviews.isPending) return <State />;
    if (reviews.isError)
        return <State state="error" title="reviews.loadError" retry={() => void reviews.refetch()} />;
    return (
        <div className="review-list">
            <p className="review-summary">
                {reviews.data.rating.average == null
                    ? t('reviews.noRatings')
                    : t('reviews.summary', {
                          average: reviews.data.rating.average,
                          count: reviews.data.rating.count,
                      })}
            </p>
            <ul className="review-entries">
                {reviews.data.items.map((review) => (
                    <li key={review.id} className="review-entry">
                        <div className="review-entry__head">
                            <strong>{review.author.name}</strong>
                            <span>{t('reviews.score', { rating: review.rating })}</span>
                        </div>
                        <DateTime value={review.createdAt} />
                        {review.text && <p className="review-text">{review.text}</p>}
                    </li>
                ))}
            </ul>
            {reviews.data.totalElements > reviews.data.size && (
                <div className="review-pages">
                    <BackButton
                        className="sg-btn sg-btn--outline"
                        label={t('reviews.previous')}
                        disabled={!page}
                        onClick={() => setPage(page - 1)}
                    />
                    <span>{t('reviews.page', { page: page + 1 })}</span>
                    <button
                        className="sg-btn sg-btn--outline"
                        disabled={(page + 1) * reviews.data.size >= reviews.data.totalElements}
                        onClick={() => setPage(page + 1)}
                    >
                        {t('reviews.next')}
                    </button>
                </div>
            )}
        </div>
    );
}
