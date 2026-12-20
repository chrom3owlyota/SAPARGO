import { useLayoutEffect, useRef } from 'react';
import { useLocation, useNavigate } from 'react-router';

const storageKey = 'sapargo.creationOrigin';
const base = 'https://sapargo.invalid';
type Origin = { path: string; index: number | null; creationKey: string };

export function creationPath(value: unknown): string | null {
    if (
        typeof value !== 'string' ||
        !value.startsWith('/') ||
        value.startsWith('//') ||
        /[\\\u0000-\u0020]/.test(value)
    )
        return null;
    try {
        const url = new URL(value, base);
        if (url.origin !== base || /^\/(create|login|register|auth|password)(\.html|\/|$)/.test(url.pathname))
            return null;
        return url.pathname + url.search + url.hash;
    } catch {
        return null;
    }
}

function readOrigin(): Origin | null {
    try {
        const value = JSON.parse(sessionStorage.getItem(storageKey) || 'null');
        return value && creationPath(value.path) ? value : null;
    } catch {
        return null;
    }
}

// Mounted in Shell so every entry point, including the chooser, records its source.
export function useRememberCreationOrigin() {
    const location = useLocation();
    const previous = useRef<{ path: string; index: number | null } | null>(null);
    useLayoutEffect(() => {
        const path = location.pathname + location.search + location.hash;
        const index = Number.isInteger(window.history.state?.idx) ? window.history.state.idx : null;
        try {
            if (location.pathname === '/create.html') {
                const stored = readOrigin();
                const origin = previous.current && creationPath(previous.current.path);
                if (origin) {
                    sessionStorage.setItem(
                        storageKey,
                        JSON.stringify({ ...previous.current, creationKey: location.key }),
                    );
                } else if (stored && (previous.current || stored.creationKey === location.key)) {
                    sessionStorage.setItem(
                        storageKey,
                        JSON.stringify({ ...stored, creationKey: location.key }),
                    );
                } else sessionStorage.removeItem(storageKey);
            }
        } catch {
            // The explicit return URL still works when browser storage is disabled.
        }
        previous.current = { path, index };
    }, [location.key, location.pathname, location.search, location.hash]);
}

export function useCreationBack() {
    const navigate = useNavigate();
    const location = useLocation();
    return () => {
        const params = new URLSearchParams(location.search);
        if (params.get('type') && params.get('back') === 'create') {
            const chooser = new URLSearchParams(params);
            for (const key of ['type', 'back', 'edit', 'repeat']) chooser.delete(key);
            const destination = '/create.html' + (chooser.size ? '?' + chooser : '');
            const state = location.state;
            if (
                state &&
                typeof state === 'object' &&
                state.creationChooser === destination &&
                window.history.state?.idx > 0
            )
                void navigate(-1);
            else void navigate(destination, { replace: true });
            return;
        }
        const search = params.get('fromSearch') || params.get('backSearch');
        const origin = readOrigin();
        const sourceId = params.get('edit') || params.get('repeat');
        const type = params.get('type');
        const source =
            sourceId &&
            type &&
            ['trip', 'cargo', 'animals', 'parcel', 'ride', 'free-transport'].includes(type)
                ? `/details.html?type=${type}&id=${encodeURIComponent(sourceId)}`
                : null;
        const destination =
            creationPath(params.get('returnTo')) ||
            (search ? '/?' + new URLSearchParams(search).toString() : null) ||
            origin?.path ||
            source ||
            '/';
        const index = window.history.state?.idx;
        // A POP restores the source page's scroll position as well as its filters.
        if (
            origin?.path === destination &&
            Number.isInteger(index) &&
            origin.index !== null &&
            index > origin.index
        ) {
            void navigate(origin.index - index);
        } else void navigate(destination, { replace: true });
    };
}
