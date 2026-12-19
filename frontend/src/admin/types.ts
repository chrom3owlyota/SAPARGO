import type { Person, Place, Restriction, Vehicle } from '../types';

export interface UserRow extends Person {
    email: string;
    phone: string | null;
    roles: string[];
    createdAt: string;
    vehicle?: Vehicle | null;
}
export interface RestrictionRow extends Restriction {
    id: string;
    status: string;
    createdAt: string;
    createdBy: Person;
    liftedAt: string | null;
    liftedBy: Person | null;
    liftReason: string | null;
}
export interface Listing {
    id: string;
    publicId: string;
    type: string;
    status: string;
    author: Person;
    from: string | null;
    to: string | null;
    removed: boolean;
    removalReason: string | null;
    authorRestricted: boolean;
    visibleInSearch: boolean;
    hasSeparateParcelPrice?: boolean;
    parcelPrice?: string | null;
    price: string | null;
    link: string;
}
export interface OrderRow {
    id: string;
    publicId: string;
    type: string;
    status: string;
    customer: Person;
    driver: Person;
    from: string;
    to: string;
    price: string | null;
}
export interface History {
    entity: string;
    status: string;
    changedAt: string;
    byAdmin: boolean;
    reason: string | null;
}
export interface AdminAction {
    id: string;
    admin: Person;
    action: string;
    reason: string;
    createdAt: string;
    targetType: string;
    targetKind: string;
    userId?: string | null;
    user?: Person | null;
    targetId: string;
    changes: Record<string, unknown>;
}
export interface OrderDetail {
    id: string;
    publicId: string;
    type: string;
    status: string;
    cancellable: boolean;
    link: string;
    participants: (Pick<UserRow, 'id' | 'name' | 'email' | 'phone'> & {
        role: string;
        activeRestrictions: RestrictionRow[];
    })[];
    history: History[];
    adminActions: AdminAction[];
    conditions: {
        from: Place | null;
        to: Place | null;
        area: Place | null;
        departureAt: string | null;
        date: string | null;
        price: string | null;
        description: string | null;
        comment: string | null;
        vehicle: Vehicle | null;
    };
}
export interface CancellationRules {
    periodDays: number;
    countThreshold: number;
    sharePercent: number;
    shareMinOrders: number;
}
export interface CancellationStats {
    role: 'CLIENT' | 'DRIVER';
    agreedOrders: number;
    cancelledOrders: number;
    sharePercent: number;
    thresholdExceeded: boolean;
}
export interface UserCancellationStats {
    rules: CancellationRules;
    periodFrom: string;
    periodTo: string;
    roles: CancellationStats[];
    openReviewId: string | null;
}
export interface CancellationRow {
    id: string;
    orderType: string;
    orderId: string;
    initiatorRole: 'CLIENT' | 'DRIVER';
    reason: string | null;
    cancelledAt: string;
    excused: boolean;
    excusedReason: string | null;
    excusedBy: Person | null;
    excusedAt: string | null;
}
export interface CancellationReviewRow {
    id: string;
    user: Pick<UserRow, 'id' | 'name' | 'email' | 'phone'>;
    role: 'CLIENT' | 'DRIVER';
    status: 'OPEN' | 'CLOSED';
    periodFrom: string;
    periodTo: string;
    agreedOrders: number;
    cancelledOrders: number;
    sharePercent: number;
    decision: 'NO_ACTION' | 'RESTRICT' | 'BLOCK' | null;
    decisionReason: string | null;
    decidedBy: Person | null;
    decidedAt: string | null;
    restrictionId: string | null;
    createdAt: string;
    updatedAt: string;
}
export interface CancellationReviewDetail {
    review: CancellationReviewRow;
    rules: CancellationRules;
    cancellations: CancellationRow[];
    previousReviews: CancellationReviewRow[];
    activeRestrictions: RestrictionRow[];
}
export function listingPlace(item: Pick<Listing, 'from' | 'to'>) {
    return [item.from, item.to].filter(Boolean).join(' → ');
}
