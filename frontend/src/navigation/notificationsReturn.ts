import type { Location } from 'react-router';
import { chatReturnPath } from '../chat/chat';
import { localReturnUrl } from './returnUrl';

const notificationsPath = '/notifications.html';
const resetPath = '/reset-password.html';

function notificationOrigin(value: unknown, fromState = false): string | null {
    const url = localReturnUrl(value);
    if (!url || url.pathname === notificationsPath) return null;
    if (
        ['/messages.html', '/login.html', '/register.html', '/forgot-password.html'].includes(url.pathname) ||
        (fromState && url.pathname === resetPath)
    )
        return url.pathname + url.search + url.hash;
    return chatReturnPath(value);
}

export function notificationsLink(location: Pick<Location, 'pathname' | 'search' | 'hash' | 'state'>): {
    to: string;
    state?: unknown;
} {
    const source = location.pathname + location.search + location.hash;
    if (location.pathname === notificationsPath) return { to: source, state: location.state };
    // Keep password reset tokens out of the notifications URL.
    if (location.pathname === resetPath) return { to: notificationsPath, state: { returnTo: source } };
    const returnTo = notificationOrigin(source);
    return { to: returnTo ? notificationsPath + '?' + new URLSearchParams({ returnTo }) : notificationsPath };
}

export function notificationsBackPath(params: URLSearchParams, state: unknown): string {
    const previous = state && typeof state === 'object' && 'returnTo' in state ? state.returnTo : null;
    return notificationOrigin(params.get('returnTo')) || notificationOrigin(previous, true) || '/';
}
