import { useEffect } from 'react';
import { useLocation } from 'react-router';
import { useLanguage } from '../i18n';

const pages: Record<string, string | null> = {
    '/create.html': 'create',
    '/details.html': 'details',
    '/login.html': 'login',
    '/auth.html': 'login',
    '/register.html': 'register',
    '/forgot-password.html': 'forgotPassword',
    '/reset-password.html': 'resetPassword',
    '/favorites.html': 'favorites',
    '/notifications.html': 'notifications',
    '/complaints.html': 'complaints',
    '/balance.html': 'balance',
    '/messages.html': 'messages',
    '/profile.html': 'profile',
    '/animals.html': 'animals',
    '/map-demo.html': 'home',
    '/user.html': null,
    '/admin.html': null,
    '/admin-user.html': null,
};

export function pageTitleKey(pathname: string, search: string): string | null {
    if (pathname === '/' || pathname === '/index.html') {
        const view = new URLSearchParams(search).get('view');
        return `pageTitles.${view === 'search' ? 'search' : view === 'my' ? 'my' : 'home'}`;
    }
    if (!Object.hasOwn(pages, pathname)) return 'pageTitles.notFound';
    const page = pages[pathname];
    return page && `pageTitles.${page}`;
}

export function usePageTitle() {
    const location = useLocation();
    const { t } = useLanguage();
    const key = pageTitleKey(location.pathname, location.search);
    const title = key && `${t(key)} · SaparGo`;
    useEffect(() => {
        if (title) document.title = title;
    }, [title]);
}
