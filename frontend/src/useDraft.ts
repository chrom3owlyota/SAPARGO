import { useEffect, useState } from 'react';

export function useDraft<T extends object>(key: string, initial: () => T) {
    const [value, setValue] = useState<T>(() => {
        const fallback = initial();
        try {
            const stored = JSON.parse(sessionStorage.getItem(key) || 'null');
            if (!stored || typeof stored !== 'object' || Array.isArray(stored)) return fallback;
            for (const name of Object.keys(fallback) as (keyof T)[]) {
                if (typeof stored[name] === typeof fallback[name]) fallback[name] = stored[name];
            }
            return fallback;
        } catch {
            return fallback;
        }
    });
    useEffect(() => {
        try {
            sessionStorage.setItem(key, JSON.stringify(value));
        } catch {
            return;
        }
    }, [key, value]);
    function clear() {
        try {
            sessionStorage.removeItem(key);
        } catch {
            return;
        }
    }
    return [value, setValue, clear] as const;
}
