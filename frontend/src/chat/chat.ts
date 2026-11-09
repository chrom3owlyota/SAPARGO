import type { Language } from '../types';
import { locales } from '../i18n';
import type { ChatMessage, ChatOrderType } from './types';

export const chatTypes: ChatOrderType[] = [
    'PASSENGER',
    'PARCEL',
    'CARGO',
    'ANIMALS',
    'PARCEL_ORDER',
    'RIDE',
    'FREE_TRANSPORT',
];
export const MAX_LENGTH = 2000;
export const chatPath = (type: string, id: string) => `/api/chats/${type}/${id}`;
export const chatUrl = (type: string, id: string) => `/messages.html?${new URLSearchParams({ type, id })}`;
export function newId() {
    if (typeof crypto.randomUUID === 'function' && window.isSecureContext) return crypto.randomUUID();
    const bytes = crypto.getRandomValues(new Uint8Array(16));
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    const hex = [...bytes].map((value) => value.toString(16).padStart(2, '0')).join('');
    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
export function merge(current: ChatMessage[], incoming: ChatMessage[]) {
    if (!incoming.length) return current;
    const byId = new Map(current.map((message) => [message.id, message]));
    for (const message of incoming) byId.set(message.id, message);
    return [...byId.values()].sort((a, b) => a.id - b.id);
}
const bishkekDay = (value: string) =>
    new Date(new Date(value).getTime() + 6 * 3600 * 1000).toISOString().slice(0, 10);
export const sameDay = (a: string, b: string) => bishkekDay(a) === bishkekDay(b);
export function clock(value: string, language: Language) {
    return new Intl.DateTimeFormat(locales[language], {
        timeZone: 'Asia/Bishkek',
        hour: '2-digit',
        minute: '2-digit',
    }).format(new Date(value));
}
export function activity(value: string, language: Language) {
    if (sameDay(value, new Date().toISOString())) return clock(value, language);
    return new Intl.DateTimeFormat(locales[language], {
        timeZone: 'Asia/Bishkek',
        day: 'numeric',
        month: 'short',
    }).format(new Date(value));
}