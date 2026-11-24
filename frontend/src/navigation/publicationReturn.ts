import { useLocation } from 'react-router';

const base = 'https://sapargo.invalid';
const pages = ['/', '/details.html', '/messages.html', '/favorites.html', '/notifications.html'];

export function profileReturnPath(value: unknown): string | null {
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
        if (!pages.includes(url.pathname)) return null;
        return url.pathname + url.search + url.hash;
    } catch {
        return null;
    }
}

export function profileLink(userId: string, source: string, hash = ''): string {
    const params = new URLSearchParams({ id: userId });
    const returnTo = profileReturnPath(source);
    if (returnTo) params.set('returnTo', returnTo);
    return `/user.html?${params}${hash}`;
}

export function useProfileLink() {
    const location = useLocation();
    const source = location.pathname + location.search + location.hash;
    return (userId: string, hash = '') => profileLink(userId, source, hash);
}