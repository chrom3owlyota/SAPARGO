import type { Location } from 'react-router';
import { localReturnUrl } from './returnUrl';

const maxReturnLength = 1000;
const authPages = ['/login.html', '/register.html', '/forgot-password.html', '/reset-password.html'];

const myOrders = (url: URL) => url.pathname === '/' && url.searchParams.get('view') === 'my';
const sameSection = (first: URL, second: URL) =>
    myOrders(first) || myOrders(second)
        ? myOrders(first) && myOrders(second)
        : first.pathname === second.pathname;
const path = (url: URL) => url.pathname + url.search + url.hash;

export function sectionLink(to: string, location: Pick<Location, 'pathname' | 'search' | 'hash'>): string {
    const target = localReturnUrl(to);
    const current = localReturnUrl(location.pathname + location.search + location.hash);
    if (!target || !current || authPages.includes(current.pathname)) return to;
    if (sameSection(target, current)) {
        const origin = current.searchParams.get('returnTo');
        if (origin && !target.searchParams.has('returnTo')) target.searchParams.set('returnTo', origin);
        return path(target);
    }
    let origin = path(current);
    if (origin.length > maxReturnLength) {
        current.searchParams.delete('returnTo');
        origin = path(current);
    }
    target.searchParams.set('returnTo', origin);
    return path(target);
}

export function withSectionReturn(to: string, params: URLSearchParams): string {
    const target = localReturnUrl(to);
    const origin = params.get('returnTo');
    if (!target || !origin || target.searchParams.has('returnTo')) return to;
    target.searchParams.set('returnTo', origin);
    return path(target);
}

export function sectionBackPath(params: URLSearchParams, current: string, fallback: string): string {
    const origin = localReturnUrl(params.get('returnTo'));
    const here = localReturnUrl(current);
    return origin && !(here && sameSection(origin, here)) ? path(origin) : fallback;
}
