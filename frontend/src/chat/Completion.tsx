import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { ReviewEditor } from '../components/Reviews';
import { Icon } from '../components/ui';
import type { Review } from '../types';
import type { ChatHeader } from './types';

const reviewTypes: Record<string, [string, string]> = {
    PASSENGER: ['passenger', 'passenger-requests'],
    PARCEL: ['parcel', 'parcel-requests'],
    CARGO: ['cargo', 'cargo-requests'],
    ANIMALS: ['cargo', 'cargo-requests'],
    PARCEL_ORDER: ['parcelOrder', 'parcel-orders'],
    RIDE: ['ride', 'ride-requests'],
    FREE_TRANSPORT: ['freeTransportRequest', 'free-transport-requests'],
};

export function Completion({ info, id }: { info: ChatHeader; id: string }) {
    const { t } = useLanguage();
    const { account } = useSession();
    const [type, resource] = reviewTypes[info.orderType];
    const review = useQuery({
        queryKey: ['review-state', type, id, account?.id],
        queryFn: ({ signal }) =>
            request<{ canReview: boolean; myReview: Review | null }>(`/api/${resource}/${id}/review`, {
                signal,
            }),
    });
    const rating = review.data?.myReview?.rating;
    const trip = ['PASSENGER', 'RIDE'].includes(info.orderType);
    return (
        <div className="chat-completion">
            {rating ? (
                <>
                    <p>{t('chat.rated')}</p>
                    <div
                        className="chat-completion__stars"
                        role="img"
                        aria-label={t('reviews.yourRating', { rating })}
                    >
                        {[1, 2, 3, 4, 5].map((star) => (
                            <span key={star} className={star <= rating ? 'is-filled' : ''}>
                                <Icon name="star" size={30} />
                            </span>
                        ))}
                    </div>
                </>
            ) : review.data?.canReview ? (
                <ReviewEditor
                    key={id}
                    type={type}
                    id={id}
                    state={review.data}
                    recipient={info.interlocutor}
                />
            ) : null}
            {review.isError && (
                <button type="button" className="sg-link-btn" onClick={() => void review.refetch()}>
                    {t('chat.loadReview')}
                </button>
            )}
            <Link className="chat-outline-button" to="/?view=search">
                {t(trip ? 'chat.findNewTrip' : 'chat.findTransport')}
            </Link>
        </div>
    );
}
