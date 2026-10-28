import { useId, useState } from 'react';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { Account } from '../types';
import { Field } from './ui';

export const normalizePhone = (value: string) => value.replace(/[\s()-]/g, '');
export const validPhone = (value: string) => /^\+[1-9]\d{7,14}$/.test(normalizePhone(value));
export function usePhone() {
    const { account, setAccount } = useSession();
    const [phone, setPhone] = useState('');
    const [error, setError] = useState('');
    return {
        phone,
        setPhone,
        error,
        required: !account?.phone,
        validate() {
            const invalid =
                !account?.phone && (!phone ? 'required' : !validPhone(phone) ? 'invalid_phone' : '');
            setError(invalid || '');
            return !invalid;
        },
        async save() {
            if (!account?.phone)
                setAccount(
                    await request<Account>('/api/account/phone', {
                        method: 'PATCH',
                        body: { phone: normalizePhone(phone) },
                    }),
                );
        },
    };
}
export function PhoneField({ phone }: { phone: ReturnType<typeof usePhone> }) {
    const { t } = useLanguage();
    const id = useId();
    if (!phone.required) return null;
    return (
        <Field id={id} name="phone" label="fields.phone" error={phone.error} hint="profile.phoneHint">
            <input
                className="sg-input"
                id={id}
                name="phone"
                type="tel"
                autoComplete="tel"
                placeholder={t('placeholders.phone')}
                value={phone.phone}
                onChange={(event) => phone.setPhone(event.target.value)}
            />
        </Field>
    );
}
