import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, request, resetCsrf } from './api';
import { isLanguage, save, saved, useLanguage } from './i18n';
import type { Account, Language, Role } from './types';

async function loadAccount({ signal }: { signal: AbortSignal }) {
    try {
        return await request<Account>('/api/account', { signal });
    } catch (error) {
        if (error instanceof ApiError && error.status === 401) return null;
        throw error;
    }
}
const SessionContext = createContext<{
    account: Account | null | undefined;
    pending: boolean;
    error: Error | null;
    role: Role;
    isAdmin: boolean;
    setRole: (role: Role) => void;
    refresh: () => Promise<Account | null>;
    logout: () => Promise<void>;
    setAccount: (account: Account) => void;
    saveLanguage: (language: Language) => Promise<void>;
    savingLanguage: boolean;
} | null>(null);

export function SessionProvider({ children }: { children: ReactNode }) {
    const client = useQueryClient();
    const { setLanguage } = useLanguage();
    const [selection, selectRole] = useState<{ accountId: string; role: Role } | null>(null);
    const [changing, setChanging] = useState(false);
    const [savingLanguage, setSavingLanguage] = useState(false);
    const languageRequest = useRef(false);
    const accountQuery = useQuery({
        queryKey: ['account'],
        queryFn: loadAccount,
        retry: false,
        staleTime: 60_000,
    });
    const account = accountQuery.data;
    useEffect(() => {
        const expired = () => {
            resetCsrf();
            if (client.getQueryData(['account'])) {
                client.setQueryData(['account'], null);
                void client
                    .cancelQueries({ predicate: (entry) => entry.queryKey[0] !== 'account' })
                    .then(() =>
                        client.removeQueries({ predicate: (entry) => entry.queryKey[0] !== 'account' }),
                    );
            }
        };
        window.addEventListener('sapargo:unauthorized', expired);
        return () => window.removeEventListener('sapargo:unauthorized', expired);
    }, [client]);
    const isAdmin = account?.roles.includes('ADMIN') ?? false;
    const role: Role =
        !isAdmin && account?.vehicle
            ? selection?.accountId === account.id
                ? selection.role
                : saved(`sapargo.role.${account.id}`, 'client') === 'driver'
                  ? 'driver'
                  : 'client'
            : 'client';
    useEffect(() => {
        if (isLanguage(account?.language)) setLanguage(account.language);
    }, [account?.id, account?.language]);
    useEffect(() => {
        document.documentElement.dataset.role = role;
    }, [role]);

    const reload = useCallback(async () => {
        setChanging(true);
        try {
            await client.cancelQueries();
            client.removeQueries({ predicate: (entry) => entry.queryKey[0] !== 'account' });
            resetCsrf();
            await client.invalidateQueries({ queryKey: ['account'], refetchType: 'none' });
            return await client.fetchQuery({
                queryKey: ['account'],
                queryFn: loadAccount,
                staleTime: 0,
                retry: false,
            });
        } finally {
            setChanging(false);
        }
    }, [client]);
    async function refresh() {
        try {
            return await reload();
        } finally {
            save('sapargo.session.changed', String(Date.now()));
        }
    }
    useEffect(() => {
        const changed = (event: StorageEvent) => {
            if (event.key === 'sapargo.session.changed') void reload().catch(() => undefined);
            if (event.key?.startsWith('sapargo.role.')) selectRole(null);
        };
        window.addEventListener('storage', changed);
        return () => window.removeEventListener('storage', changed);
    }, [reload]);

    return (
        <SessionContext
            value={{
                account,
                pending: accountQuery.isPending || changing,
                error: accountQuery.error,
                role,
                isAdmin,
                setRole(next) {
                    if (isAdmin || !account?.vehicle) return;
                    selectRole({ accountId: account.id, role: next });
                    save(`sapargo.role.${account.id}`, next);
                },
                refresh,
                savingLanguage,
                async saveLanguage(next) {
                    if (languageRequest.current) return;
                    setLanguage(next);
                    if (!account) return;
                    languageRequest.current = true;
                    setSavingLanguage(true);
                    try {
                        await request('/api/account/language', { method: 'PATCH', body: { language: next } });
                        client.setQueryData<Account | null>(['account'], (current) =>
                            current?.id === account.id ? { ...current, language: next } : current,
                        );
                    } finally {
                        languageRequest.current = false;
                        setSavingLanguage(false);
                    }
                },
                async logout() {
                    await request('/api/auth/logout', { method: 'POST' });
                    await refresh();
                },
                setAccount(next) {
                    client.setQueryData(['account'], next);
                },
            }}
        >
            {children}
        </SessionContext>
    );
}

export function useSession() {
    const context = useContext(SessionContext);
    if (!context) throw new Error('SessionProvider is missing');
    return context;
}
