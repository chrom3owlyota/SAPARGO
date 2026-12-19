import type { PublicationType } from '../types';

export function priceLimit(type: PublicationType) {
    return type === 'cargo' || type === 'animals' || type === 'free-transport' ? 300_000 : 20_000;
}

export function priceError(value: string, limit: number) {
    if (!value) return 'required';
    return /^\d+$/.test(value) && Number(value) >= 1 && Number(value) <= limit ? '' : 'invalid_price';
}
