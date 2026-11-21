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
    status: 'AWAITING_PAYMENT' | 'ACTIVE' | 'DISABLED' | 'EXPIRED';
    createdAt: string;
    demoPaidAt: string | null;
    startsAt: string | null;
    endsAt: string | null;
    activatedBy: string | null;
    disabledAt: string | null;
    disabledBy: string | null;
    ownerId: string;
    activationSource: 'ADMIN' | 'SYSTEM' | null;
    terminatedAt: string | null;
    terminationReason: string | null;
    paymentId: string | null;
    paymentMethod: 'DIRECT_DEMO' | 'BALANCE' | null;
    balanceOperationId: string | null;
};
export type PaymentIntent = {
    requestId: string;
    method: 'DIRECT_DEMO' | 'BALANCE';
    outcome: 'SUCCESS' | 'FAILED';
};
export type BatchPaymentIntent = {
    items: { promotionId: string; requestId: string }[];
    method: PaymentIntent['method'];
    outcome: PaymentIntent['outcome'];
};

export type Payment = PaymentIntent & {
    id: string;
    promotionId: string;
    ownerId: string;
    amount: number | string;
    createdAt: string;
    paidAt: string | null;
    startsAt: string | null;
    endsAt: string | null;
    balanceOperationId: string | null;
    balanceAfter: string | number | null;
    requestedOutcome?: 'SUCCESS' | 'FAILED';
    failureCode?: string | null;
    legacy: boolean;
};
export type OwnerView = { available: boolean; requests: Promotion[] };

export function activeEffects(type: string, ids: string[], signal?: AbortSignal) {
    return ids.length
        ? request<Effect[]>(query('/api/promotions/active', { type, ids: ids.join(',') }), { signal })
        : Promise.resolve([]);
}

export function nextExpiry(times: string[]) {
    if (!times.length) return false;
    return Math.max(1000, Math.min(30_000, Math.min(...times.map(Date.parse)) - Date.now() + 250));
}

export function useTariffs() {
    return useQuery({
        queryKey: ['promotions', 'tariffs'],
        queryFn: ({ signal }) => request<Tariff[]>('/api/promotions/tariffs', { signal }),
    });
}

export function usePromotionAction() {
    const client = useQueryClient();
    return async <T = unknown>(path: string, body?: unknown, method = 'POST'): Promise<T> => {
        try {
            return await request<T>(path, { method, body });
        } finally {
            await client.invalidateQueries({
                predicate: ({ queryKey }) =>
                    [
                        'promotions',
                        'search',
                        'home-discover',
                        'publication',
                        'orders',
                        'balance',
                        'balance-operations',
                        'balance-operation',
                        'admin',
                    ].includes(String(queryKey[0])),
            });
        }
    };
}
