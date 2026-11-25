import { useLocation } from 'react-router';
import { chatTypes } from '../chat/chat';
import type { ChatOrderType } from '../chat/types';
import { localReturnUrl } from './returnUrl';

const pages = [
    '/',
    '/details.html',
    '/messages.html',
    '/favorites.html',
    '/notifications.html',
    '/profile.html',
    '/admin.html',
];
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function profileReturnPath(value: unknown): string | null {
    const url = localReturnUrl(value);
    if (!url) return null;
    if (url.pathname === '/index.html') url.pathname = '/';
    if (!pages.includes(url.pathname)) return null;
    if (url.pathname === '/messages.html') {
        const type = url.searchParams.get('type');
        const id = url.searchParams.get('id');
        if ((type || id) && (!chatTypes.includes(type as ChatOrderType) || !uuid.test(id || ''))) return null;
    }
    return url.pathname + url.search + url.hash;
}

export function publicProfileLink(id: string, source: string, hash = ''): string {
    const params = new URLSearchParams({ id });
    const returnTo = profileReturnPath(source);
    if (returnTo) params.set('returnTo', returnTo);
    return `/user.html?${params}${hash}`;
}

export function usePublicProfileLink() {
    const location = useLocation();
    const source = location.pathname + location.search + location.hash;
    return (id: string, hash = '') => publicProfileLink(id, source, hash);
}

export function publicProfileBackLink(params: URLSearchParams, state: unknown, own: boolean) {
    const previous = state && typeof state === 'object' && 'returnTo' in state ? state.returnTo : null;
    const to = profileReturnPath(params.get('returnTo')) ?? profileReturnPath(previous);
    if (to) return { to, label: 'common.back' };
    return own ? { to: '/profile.html', label: 'nav.profile' } : { to: '/?view=search', label: 'nav.search' };
}
