import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useLanguage } from '../i18n';
import type { Page, TripRequest } from '../types';
import { ReviewEditor } from '../components/Reviews';
import { State } from '../components/ui';
import { BackButton } from '../components/Back';

export function TripReviews({ tripId }: { tripId: string }) {
    const { t } = useLanguage();
    const [open, setOpen] = useState(false);
    return (
        <div className="review-widget">
            <button
                className="sg-btn sg-btn--outline sg-btn--sm"
                aria-expanded={open}
                onClick={() => setOpen(!open)}
            >
                {t('reviews.tripParticipants')}
            </button>
            {open && (
                <>
                    <Participants tripId={tripId} type="passenger" />
                    <Participants tripId={tripId} type="parcel" />
                </>
            )}
        </div>
    );
}

function Participants({ tripId, type }: { tripId: string; type: 'passenger' | 'parcel' }) {
    const { t } = useLanguage();
    const [page, setPage] = useState(0);
    const result = useQuery({
        queryKey: ['orders', 'trip-reviews', tripId, type, page],
        queryFn: ({ signal }) =>
            request<Page<TripRequest>>(`/api/trips/${tripId}/${type}-requests?page=${page}&size=10`, {
                signal,
            }),
    });
    if (result.isPending) return <State />;
    if (result.isError) return <State state="error" retry={() => void result.refetch()} />;
    return (
        <div>
            {result.data.items.map((entry) => {
                const recipient = entry.passenger || entry.sender;
                return (
                    recipient && (
                        <ReviewEditor
                            key={entry.id}
                            type={type}
                            id={entry.id}
                            state={entry}
                            recipient={recipient}
                        />
                    )
                );
            })}
            {result.data.totalElements > result.data.size && (
                <nav className="review-pages" aria-label={t('future.pagination')}>
                    <BackButton
                        className="sg-btn sg-btn--outline"
                        label={t('reviews.previous')}
                        disabled={!page}
                        onClick={() => setPage(page - 1)}
                    />
                    <span>{t('reviews.page', { page: page + 1 })}</span>
                    <button
                        className="sg-btn sg-btn--outline"
                        disabled={(page + 1) * result.data.size >= result.data.totalElements}
                        onClick={() => setPage(page + 1)}
                    >
                        {t('reviews.next')}
                    </button>
                </nav>
            )}
        </div>
    );
}
