import { useLocation } from 'react-router';
import { chatReturnPath, chatTypes } from '../chat/chat';
import type { ChatOrderType } from '../chat/types';

const base = 'https://sapargo.invalid';

function profileOrigin(value: unknown): string | null {
    const page = chatReturnPath(value);
    if (page) return page;
    if (
        typeof value !== 'string' ||
        !value.startsWith('/') ||
        value.startsWith('//') ||
        /[\\\u0000-\u0020]/.test(value)
    )
        return null;
    try {
        const url = new URL(value, base);
        const type = url.searchParams.get('type');
        const id = url.searchParams.get('id');
        if (url.origin !== base || url.pathname !== '/messages.html') return null;
        if (
            (type || id) &&
            (!chatTypes.includes(type as ChatOrderType) ||
                !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(id || ''))
        )
            return null;
        return url.pathname + url.search + url.hash;
    } catch {
        return null;
    }
}

export function publicProfileLink(id: string, source: string): string {
    const params = new URLSearchParams({ id });
    const returnTo = profileOrigin(source);
    if (returnTo) params.set('returnTo', returnTo);
    return `/user.html?${params}`;
}

export function usePublicProfileLink() {
    const location = useLocation();
    const source = location.pathname + location.search + location.hash;
    return (id: string) => publicProfileLink(id, source);
}

export function publicProfileBackPath(params: URLSearchParams, state: unknown, own: boolean): string {
    const previous = state && typeof state === 'object' && 'returnTo' in state ? state.returnTo : null;
    const currentId = params.get('id');
    for (const value of [params.get('returnTo'), previous]) {
        const path = profileOrigin(value);
        if (!path) continue;
        const url = new URL(path, base);
        if (url.pathname === '/user.html' && url.searchParams.get('id') === currentId) continue;
        return path;
    }
    return own ? '/profile.html' : '/?view=search';
}
