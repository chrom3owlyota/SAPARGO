import { useLocation } from 'react-router';
import { chatTypes } from '../chat/chat';
import type { ChatOrderType } from '../chat/types';

const base = 'https://sapargo.invalid';

// Validate list origins separately from conversation origins. Detail pages,
// authentication redirects and external URLs are never valid list origins.
export function listPath(value: unknown): string | null {
    if (
        typeof value !== 'string' ||
        !value.startsWith('/') ||
        value.startsWith('//') ||
        /[\\\u0000-\u0020]/.test(value)
    )
        return null;
    try {
        const url = new URL(value, base);
        if (url.origin !== base) return null;
        if (url.pathname === '/index.html') url.pathname = '/';
        if (
            url.pathname === '/'
                ? ![null, 'search', 'my'].includes(url.searchParams.get('view'))
                : !['/favorites.html', '/notifications.html'].includes(url.pathname)
        )
            return null;
        return url.pathname + url.search + url.hash;
    } catch {
        return null;
    }
}

export function publicationLink(href: string, source: string): string {
    const returnTo = publicationOrigin(source);
    const url = new URL(href, base);
    if (!returnTo || url.origin !== base || url.pathname !== '/details.html') return href;
    url.searchParams.set('returnTo', returnTo);
    return url.pathname + url.search + url.hash;
}

// Orders opened from a conversation return to that exact dialog. Keep the list
// validator restricted to lists, and require a valid order selection for chats.
function publicationOrigin(value: unknown): string | null {
    const list = listPath(value);
    if (list) return list;
    if (
        typeof value !== 'string' ||
        !value.startsWith('/') ||
        value.startsWith('//') ||
        /[\\\u0000-\u0020]/.test(value)
    )
        return null;
    try {
        const url = new URL(value, base);
        if (
            url.origin !== base ||
            url.pathname !== '/messages.html' ||
            !chatTypes.includes(url.searchParams.get('type') as ChatOrderType) ||
            !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(
                url.searchParams.get('id') || '',
            )
        )
            return null;
        return url.pathname + url.search + url.hash;
    } catch {
        return null;
    }
}

export function usePublicationLink() {
    const location = useLocation();
    const source = location.pathname + location.search + location.hash;
    return (href: string) => publicationLink(href, source);
}

export function publicationBackPath(params: URLSearchParams, state: unknown): string {
    const previous = state && typeof state === 'object' && 'returnTo' in state ? state.returnTo : null;
    return (
        publicationOrigin(params.get('returnTo')) ||
        publicationOrigin(previous) ||
        (params.get('from') === 'my' ? '/?view=my' : '/?view=search')
    );
}

export function listPage(value: string | null): number {
    if (!value || !/^\d+$/.test(value)) return 0;
    const page = Number(value);
    return Number.isSafeInteger(page) && page <= 2147483647 ? page : 0;
}
