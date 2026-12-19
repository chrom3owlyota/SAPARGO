import { useMutation, useQuery, useQueryClient, useIsMutating } from '@tanstack/react-query';
import { Link } from 'react-router';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { PublicationType } from '../types';
import { FormError, Icon } from './ui';

export interface Favorite {
    id: string;
    listingType: string;
    listingId: string;
    requestType?: 'CARGO' | 'ANIMALS' | null;
    available: boolean;
    title: string;
    status: string;
    from: string | null;
    to: string | null;
    hasSeparateParcelPrice?: boolean;
    parcelPrice?: string | null;
    price: string | null;
    priceUnit: 'PER_TRIP' | 'PER_HOUR' | 'NEGOTIABLE' | null;
    state: FavoriteState;
    departureAt?: string | null;
    date?: string | null;
    weightKg?: string | number | null;
    passengers?: number | null;
    offeredSeats?: number | null;
}
export type FavoriteState = 'ACTIVE' | 'WITHDRAWN' | 'COMPLETED' | 'EXPIRED' | 'DELETED';
export const favoriteTypes: Record<PublicationType, string> = {
    trip: 'TRIP',
    cargo: 'CARGO_REQUEST',
    animals: 'CARGO_REQUEST',
    parcel: 'PARCEL_ORDER',
    ride: 'RIDE_REQUEST',
    'free-transport': 'FREE_TRANSPORT',
};
export function useFavorites() {
    const { account } = useSession();
    return useQuery({
        queryKey: ['favorites', account?.id],
        enabled: !!account,
        queryFn: ({ signal }) => request<Favorite[]>('/api/favorites', { signal }),
    });
}
export function FavoriteButton({
    type,
    id,
    entry,
}: {
    type?: PublicationType;
    id: string;
    entry?: Favorite;
}) {
    const { account } = useSession();
    const { t } = useLanguage();
    const client = useQueryClient();
    const favorites = useFavorites();
    const listingType = entry?.listingType || (type ? favoriteTypes[type] : '');
    const existing =
        entry || favorites.data?.find((item) => item.listingType === listingType && item.listingId === id);
    const mutationKey = ['favorite', account?.id, listingType, id];
    const busy = useIsMutating({ mutationKey }) > 0;
    const mutation = useMutation({
        mutationKey,
        mutationFn: async () => {
            if (existing) {
                await request(`/api/favorites/${existing.id}`, { method: 'DELETE' });
                client.setQueryData<Favorite[]>(['favorites', account?.id], (current) =>
                    current?.filter((item) => item.id !== existing.id),
                );
            } else {
                const saved = await request<Favorite>('/api/favorites', {
                    method: 'POST',
                    body: { listingType, listingId: id },
                });
                client.setQueryData<Favorite[]>(['favorites', account?.id], (current) => [
                    saved,
                    ...(current || []).filter((item) => item.id !== saved.id),
                ]);
            }
            await client.invalidateQueries({ queryKey: ['favorites'] });
        },
    });
    const label = t(existing ? 'favorites.remove' : 'favorites.add');
    if (!account)
        return (
            <Link
                className="sg-icon-btn favorite-button"
                to={`/login.html?${new URLSearchParams({ next: window.location.pathname + window.location.search })}`}
                aria-label={label}
            >
                <Icon name="heart" size={20} />
            </Link>
        );
    return (
        <span className="favorite-control">
            <button
                type="button"
                className={`sg-icon-btn favorite-button${existing ? ' is-active' : ''}`}
                aria-label={label}
                aria-pressed={!!existing}
                disabled={busy || favorites.isPending}
                onClick={() => {
                    if (favorites.isError) void favorites.refetch();
                    else if (!busy) mutation.mutate();
                }}
                title={favorites.isError ? t('states.retry') : label}
            >
                <Icon name="heart" size={20} />
            </button>
            <FormError error={mutation.error || favorites.error} />
        </span>
    );
}
