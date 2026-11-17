import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import type { AccountRules } from '../accountRules';
import { useLanguage } from '../i18n';
import { Field, FormError, Icon } from './ui';

export function useAccountRules(enabled = true) {
    return useQuery({
        queryKey: ['account-rules'],
        queryFn: ({ signal }) => request<AccountRules>('/api/auth/rules', { signal }),
        staleTime: 60_000,
        retry: false,
        enabled,
    });
}

export function AccountRulesNotice({ query }: { query: ReturnType<typeof useAccountRules> }) {
    const { t } = useLanguage();
    if (query.error)
        return (
            <div>
                <FormError error={query.error} />
                <button type="button" className="sg-btn sg-btn--outline" onClick={() => void query.refetch()}>
                    {t('accountRules.retry')}
                </button>
            </div>
        );
    return query.data ? null : <p role="status">{t('accountRules.loading')}</p>;
}

export function PasswordVisibilityButton({ visible, onToggle }: { visible: boolean; onToggle: () => void }) {
    const { t } = useLanguage();
    return (
        <button
            type="button"
            className="auth-password__toggle"
            aria-label={t(visible ? 'authUi.hidePassword' : 'authUi.showPassword')}
            aria-pressed={visible}
            onClick={onToggle}
        >
            <Icon name="eye" size={20} />
        </button>
    );
}

export function NewPasswordFields({
    id,
    password,
    confirmation,
    onChange,
    errors,
    rules,
    visible,
    onToggle,
}: {
    id: string;
    password: string;
    confirmation: string;
    onChange: (name: 'password' | 'passwordConfirmation', value: string) => void;
    errors: Record<string, string>;
    rules?: AccountRules;
    visible: boolean;
    onToggle: () => void;
}) {
    const [confirmationVisible, setConfirmationVisible] = useState(false);
    return (
        <>
            {(['password', 'passwordConfirmation'] as const).map((name) => (
                <Field
                    key={name}
                    id={`${id}-${name}`}
                    name={name}
                    label={
                        name === 'password'
                            ? 'future.password.newPassword'
                            : 'future.password.confirmPassword'
                    }
                    error={errors[name]}
                    hint={name === 'password' && rules ? 'accountRules.passwordHint' : undefined}
                    params={rules ? { ...rules } : undefined}
                >
                    <div className="auth-password">
                        <input
                            id={`${id}-${name}`}
                            name={name}
                            className="sg-input"
                            type={(name === 'password' ? visible : confirmationVisible) ? 'text' : 'password'}
                            autoComplete="new-password"
                            required
                            value={name === 'password' ? password : confirmation}
                            aria-invalid={!!errors[name]}
                            aria-describedby={
                                [
                                    name === 'password' && rules ? `${id}-${name}-hint` : '',
                                    errors[name] ? `${id}-${name}-error` : '',
                                ]
                                    .filter(Boolean)
                                    .join(' ') || undefined
                            }
                            onChange={(event) => onChange(name, event.target.value)}
                        />
                        <PasswordVisibilityButton
                            visible={name === 'password' ? visible : confirmationVisible}
                            onToggle={
                                name === 'password'
                                    ? onToggle
                                    : () => setConfirmationVisible(!confirmationVisible)
                            }
                        />
                    </div>
                </Field>
            ))}
        </>
    );
}
