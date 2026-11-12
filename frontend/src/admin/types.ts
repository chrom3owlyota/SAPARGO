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
    from: string;
    to: string;
    removed: boolean;
    removalReason: string | null;
    authorRestricted: boolean;
    visibleInSearch: boolean;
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
