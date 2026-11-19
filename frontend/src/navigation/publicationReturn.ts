import { useLocation } from 'react-router';

const base = 'https://sapargo.invalid';

// Only list pages may be return destinations. A detail page cannot point back to itself
// or another detail page, an authentication redirect, or an external site.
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
    const returnTo = listPath(source);
    const url = new URL(href, base);
    if (!returnTo || url.origin !== base || url.pathname !== '/details.html') return href;
    url.searchParams.set('returnTo', returnTo);
    return url.pathname + url.search + url.hash;
}

export function usePublicationLink() {
    const location = useLocation();
    const source = location.pathname + location.search + location.hash;
    return (href: string) => publicationLink(href, source);
}

export function publicationBackPath(params: URLSearchParams, state: unknown): string {
    const previous = state && typeof state === 'object' && 'returnTo' in state ? state.returnTo : null;
    return (
        listPath(params.get('returnTo')) ||
        listPath(previous) ||
        (params.get('from') === 'my' ? '/?view=my' : '/?view=search')
    );
}

export function listPage(value: string | null): number {
    if (!value || !/^\d+$/.test(value)) return 0;
    const page = Number(value);
    return Number.isSafeInteger(page) && page <= 2147483647 ? page : 0;
}
