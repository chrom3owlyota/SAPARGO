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
const navigationBase = 'https://sapargo.invalid';
export function chatReturnPath(value: unknown): string | null {
    if (typeof value !== 'string' || !value.startsWith('/') || /[\\\u0000-\u0020]/.test(value)) return null;
    try {
        const url = new URL(value, navigationBase);
        if (
            url.origin !== navigationBase ||
            ![
                '/',
                '/index.html',
                '/profile.html',
                '/user.html',
                '/details.html',
                '/notifications.html',
                '/favorites.html',
                '/complaints.html',
                '/balance.html',
                '/create.html',
                '/admin.html',
                '/map-demo.html',
            ].includes(url.pathname)
        )
            return null;
        return url.pathname + url.search + url.hash;
    } catch {
        return null;
    }
}
export function chatListUrl(params: URLSearchParams): string {
    const next = new URLSearchParams(params);
    next.delete('type');
    next.delete('id');
    return `/messages.html${next.size ? `?${next}` : ''}`;
}
export function messagesUrl(source: string): string {
    const url = new URL(source, navigationBase);
    if (url.origin === navigationBase && url.pathname === '/messages.html')
        return chatListUrl(url.searchParams);
    const returnTo = chatReturnPath(source);
    return `/messages.html${returnTo ? `?${new URLSearchParams({ returnTo })}` : ''}`;
}
export function chatUrl(type: string, id: string, source = ''): string {
    const url = new URL(messagesUrl(source), navigationBase);
    url.searchParams.set('type', type);
    url.searchParams.set('id', id);
    return url.pathname + url.search;
}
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
