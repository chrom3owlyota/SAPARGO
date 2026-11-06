import { useQuery, useQueryClient } from '@tanstack/react-query';
import { query, request } from '../api';

export const listingTypes: Record<string, string> = {
    trip: 'TRIP',
    cargo: 'CARGO',
    animals: 'ANIMALS',
    parcel: 'PARCEL_ORDER',
    ride: 'RIDE_REQUEST',
    'free-transport': 'FREE_TRANSPORT',
};

export type Kind = 'BOOST' | 'HIGHLIGHT' | 'URGENT';
export type Tariff = { kind: Kind; price: number };
export type Effect = { listingId: string; kind: Kind; endsAt: string };
export type Promotion = Tariff & {
    id: string;
    listingType: string;
    listingId: string;
    ownerName: string;
    status: 'AWAITING_PAYMENT' | 'AWAITING_ACTIVATION' | 'ACTIVE' | 'DISABLED' | 'EXPIRED';
    createdAt: string;
    demoPaidAt: string | null;
    startsAt: string | null;
    endsAt: string | null;
    activatedBy: string | null;
    disabledAt: string | null;
    disabledBy: string | null;
};
export type OwnerView = { available: boolean; requests: Promotion[] };

export function activeEffects(type: string, ids: string[], signal?: AbortSignal) {
    return ids.length
        ? request<Effect[]>(query('/api/promotions/active', { type, ids: ids.join(',') }), { signal })
        : Promise.resolve([]);
}

export function nextExpiry(times: string[]) {
    if (!times.length) return false;
    return Math.max(1000, Math.min(...times.map(Date.parse)) - Date.now() + 250);
}

export function useTariffs() {
    return useQuery({
        queryKey: ['promotions', 'tariffs'],
        queryFn: ({ signal }) => request<Tariff[]>('/api/promotions/tariffs', { signal }),
    });
}

export function usePromotionAction() {
    const client = useQueryClient();
    return async (path: string, body?: unknown, method = 'POST') => {
        try {
            await request(path, { method, body });
        } finally {
            await client.invalidateQueries({
                predicate: ({ queryKey }) =>
                    queryKey[0] === 'promotions' ||
                    queryKey[0] === 'search' ||
                    queryKey[0] === 'home-discover' ||
                    (queryKey[0] === 'admin' && queryKey[2] === 'promotions'),
            });
        }
    };
}
