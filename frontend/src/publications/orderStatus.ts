import type { Cargo, Parcel, Ride, Trip } from '../types';

export function orderStatus(item: Trip | Cargo | Parcel | Ride): string {
    if ('driver' in item || item.status !== 'OPEN') return item.status;
    const open = 'acceptingOffers' in item ? item.acceptingOffers : item.active;
    return open ? item.status : 'EXPIRED';
}