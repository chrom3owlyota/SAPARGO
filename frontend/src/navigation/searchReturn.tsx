import {
    createContext,
    useContext,
    useLayoutEffect,
    useMemo,
    useRef,
    useState,
    type MouseEvent,
    type ReactNode,
} from 'react';
import { useLocation, useNavigate, useNavigationType } from 'react-router';

interface Origin {
    path: string;
    key: string;
    index: number | null;
    scroll: number;
}
interface Entry {
    path: string;
    key: string;
    index: number | null;
    search: boolean;
    origin: Origin | null;
    parentSearch?: string;
}
const storageKey = 'sapargo.search.origins';
const base = 'https://sapargo.invalid';
const pages = new Set([
    '/',
    '/index.html',
    '/profile.html',
    '/favorites.html',
    '/notifications.html',
    '/details.html',
    '/messages.html',
    '/create.html',
    '/balance.html',
    '/admin.html',
    '/user.html',
    '/complaints.html',
    '/login.html',
    '/register.html',
    '/forgot-password.html',
    '/reset-password.html',
    '/auth.html',
    '/admin-user.html',
    '/map-demo.html',
]);

function isSearch(path: string) {
    const url = new URL(path, base);
    return (
        url.pathname === '/animals.html' ||
        (['/', '/index.html'].includes(url.pathname) && url.searchParams.get('view') === 'search')
    );
}

export function searchBackPath(value: unknown): string | null {
    if (
        typeof value !== 'string' ||
        !value.startsWith('/') ||
        value.startsWith('//') ||
        /[\\\u0000-\u0020]/.test(value)
    )
        return null;
    try {
        const url = new URL(value, base);
        if (url.origin !== base || !pages.has(url.pathname) || isSearch(value)) return null;
        if (url.pathname === '/index.html') url.pathname = '/';
        return url.pathname + url.search + url.hash;
    } catch {
        return null;
    }
}

function readOrigins(): Record<string, Origin> {
    try {
        const data = JSON.parse(sessionStorage.getItem(storageKey) || '{}');
        if (!data || typeof data !== 'object' || Array.isArray(data)) return {};
        return Object.fromEntries(
            Object.entries(data).filter((entry): entry is [string, Origin] => {
                const value = entry[1] as Origin | null;
                return (
                    !!value &&
                    !!searchBackPath(value.path) &&
                    typeof value.key === 'string' &&
                    (value.index === null || (Number.isSafeInteger(value.index) && value.index >= 0)) &&
                    Number.isFinite(value.scroll) &&
                    value.scroll >= 0
                );
            }),
        );
    } catch {
        return {};
    }
}

function historyIndex(): number | null {
    const index = window.history.state?.idx;
    return Number.isSafeInteger(index) && index >= 0 ? index : null;
}

const SearchReturnContext = createContext<{
    href: string;
    restoredScroll?: number;
    onClick?: (event: MouseEvent<HTMLAnchorElement>) => void;
}>({ href: '/' });

// Record the entry page once; filter changes, pagination and detail visits keep it.
// Entry keys also preserve the destination when the search page is reloaded.
export function SearchReturnProvider({ children }: { children: ReactNode }) {
    const location = useLocation();
    const navigation = useNavigationType();
    const navigate = useNavigate();
    const previous = useRef<Entry | null>(null);
    const [origins] = useState(readOrigins);
    const path = location.pathname + location.search + location.hash;
    const searching = isSearch(path);
    const origin = useMemo(() => {
        if (!searching) return null;
        const last = previous.current;
        if (navigation === 'POP' || !last) return origins[location.key] || null;
        if (last.search || last.parentSearch === path) return last.origin;
        const source = searchBackPath(last.path);
        return source ? { path: source, key: last.key, index: last.index, scroll: window.scrollY } : null;
    }, [location.key, navigation, path, searching, origins]);

    // A history POP cannot carry new state. Match the saved origin to the entry we reached.
    const restoredScroll = useMemo(() => {
        const last = previous.current;
        if (navigation === 'POP' && last?.search && last.origin?.key === location.key)
            return last.origin.scroll;
        return undefined;
    }, [location.key, navigation]);

    useLayoutEffect(() => {
        const last = previous.current;
        previous.current = {
            path,
            key: location.key,
            index: historyIndex(),
            search: searching,
            origin,
            ...(!searching && last?.search ? { origin: last.origin, parentSearch: last.path } : {}),
        };
        if (!searching || !origin) return;
        origins[location.key] = origin;
        try {
            sessionStorage.setItem(
                storageKey,
                JSON.stringify(Object.fromEntries(Object.entries(origins).slice(-60))),
            );
        } catch {
            // Navigation still works when browser storage is unavailable.
        }
    }, [location.key, origin, origins, path, searching]);

    return (
        <SearchReturnContext
            value={{
                href: origin?.path || '/',
                restoredScroll,
                onClick(event) {
                    if (
                        event.button !== 0 ||
                        event.metaKey ||
                        event.ctrlKey ||
                        event.shiftKey ||
                        event.altKey
                    )
                        return;
                    event.preventDefault();
                    const index = historyIndex();
                    if (origin?.index != null && index != null && index > origin.index)
                        void navigate(origin.index - index);
                    else
                        void navigate(origin?.path || '/', {
                            state: { searchReturnScroll: origin?.scroll || 0 },
                        });
                },
            }}
        >
            {children}
        </SearchReturnContext>
    );
}

export function useSearchReturn() {
    return useContext(SearchReturnContext);
}
