import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { query, request } from '../api';
import { locales, useLanguage } from '../i18n';
import { Icon } from './ui';
import { usePublicProfileLink } from '../navigation/profileReturn';

interface Rating {
    userId: string;
    average: number | null;
    count: number;
}
interface WaitingRating {
    userId: string;
    resolve: (rating: Rating) => void;
    reject: (error: unknown) => void;
}
let waiting: WaitingRating[] = [];

function loadRating(userId: string): Promise<Rating> {
    return new Promise((resolve, reject) => {
        waiting.push({ userId, resolve, reject });
        if (waiting.length === 1)
            queueMicrotask(() => {
                void flushRatings();
            });
    });
}
async function flushRatings() {
    const pending = waiting;
    waiting = [];
    const ids = [...new Set(pending.map((entry) => entry.userId))];
    for (let index = 0; index < ids.length; index += 50) {
        const batch = ids.slice(index, index + 50);
        const entries = pending.filter((entry) => batch.includes(entry.userId));
        try {
            const ratings = await request<Rating[]>(
                query('/api/reviews/ratings', { userIds: batch.join(',') }),
            );
            for (const entry of entries) {
                const rating = ratings.find((value) => value.userId === entry.userId);
                if (rating) entry.resolve(rating);
                else entry.reject(new Error('Rating missing from response'));
            }
        } catch (error) {
            entries.forEach((entry) => entry.reject(error));
        }
    }
}
export function RatingBadge({ userId }: { userId: string }) {
    const { language, t } = useLanguage();
    const profileLink = usePublicProfileLink();
    const result = useQuery({
        queryKey: ['rating', userId],
        queryFn: () => loadRating(userId),
        staleTime: 60_000,
    });
    const rating = result.data;
    return (
        <Link className="sg-inline-action review-rating" to={`${profileLink(userId)}#reviews`}>
            <Icon name="star" size={16} />
            {rating
                ? rating.average === null
                    ? t('reviews.noRatings')
                    : `${new Intl.NumberFormat(locales[language], { minimumFractionDigits: 1, maximumFractionDigits: 1 }).format(rating.average)} · ${rating.count}`
                : t(result.isError ? 'reviews.ratingUnavailable' : 'reviews.loadingRating')}
        </Link>
    );
}
