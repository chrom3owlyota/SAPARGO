import { useId, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { Account } from '../types';
import {
    acceptsPhone,
    compactPhone,
    phoneError,
    splitPhone,
    type PhoneCountry,
    type PhoneValue,
} from '../phone';
import { Field } from './ui';
import '../styles/phone.css';

// Contact links remain readable for older numbers outside the supported editor catalog.
export const normalizePhone = compactPhone;
export const validPhone = (value: string) => /^\+[1-9]\d{7,14}$/.test(normalizePhone(value));

function countryFlag(id: string) {
    return /^[A-Z]{2}$/.test(id)
        ? String.fromCodePoint(...Array.from(id, (letter) => letter.charCodeAt(0) + 127397))
        : '';
}

export function usePhoneNumber(initial = '') {
    const catalog = useQuery({
        queryKey: ['phone-countries'],
        queryFn: () => request<PhoneCountry[]>('/api/phone-countries'),
        staleTime: 60 * 60 * 1000,
    });
    const [edited, setEdited] = useState<PhoneValue | null>(null);
    const [error, setError] = useState('');
    const countries = catalog.data || [];
    const value = edited || splitPhone(initial, countries);
    const country = countries.find((entry) => entry.id === value.country);
    const phone = country ? country.callingCode + compactPhone(value.national) : value.national;
    function setValue(next: PhoneValue) {
        setEdited(next);
        setError(phoneError(next, countries, true));
    }
    function validationError(optional = false) {
        return !value.national && optional
            ? ''
            : !catalog.data
              ? 'phone_catalog_unavailable'
              : phoneError(value, countries, optional);
    }
    return {
        value,
        validationError,
        countries,
        catalog,
        error,
        setError,
        phone,
        body: { phone, phoneCountry: value.country },
        setCountry(id: string) {
            setValue({ ...value, country: id });
        },
        setNational(national: string, pasted = false) {
            const compact = compactPhone(national);
            const international = splitPhone(national, countries, value.country);
            const matchesInternational = countries.some(
                (entry) => entry.id === international.country && acceptsPhone(entry, international.national),
            );
            setValue(
                compact.startsWith('+') ||
                    (compact.startsWith('00') &&
                        !(country && acceptsPhone(country, compact)) &&
                        (pasted || matchesInternational))
                    ? international
                    : { ...value, national: compact },
            );
        },
        validate(optional = false) {
            const invalid = validationError(optional);
            setError(invalid);
            return !invalid;
        },
    };
}

export function usePhone() {
    const { account, setAccount } = useSession();
    const input = usePhoneNumber();
    return {
        ...input,
        required: !account?.phone,
        validate() {
            return !!account?.phone || input.validate();
        },
        async save() {
            if (account?.phone) return;
            if (!input.validate()) throw new ApiError(400, 'validation_failed');
            try {
                setAccount(
                    await request<Account>('/api/account/phone', { method: 'PATCH', body: input.body }),
                );
            } catch (caught) {
                if (caught instanceof ApiError)
                    input.setError(caught.fieldErrors.phone || caught.fieldErrors.phoneCountry || '');
                throw caught;
            }
        },
    };
}

export function PhoneInput({
    phone,
    id,
    error,
    optional = false,
    onEdit,
    label = 'fields.phone',
    name = 'phone',
}: {
    phone: ReturnType<typeof usePhoneNumber>;
    id: string;
    error?: string;
    optional?: boolean;
    onEdit?: () => void;
    label?: string;
    name?: string;
}) {
    const { language, t } = useLanguage();
    const selected = phone.countries.find((entry) => entry.id === phone.value.country);
    const invalid = error || phone.error;
    return (
        <Field id={id} name={name} label={label} error={invalid}>
            <div className="phone-input">
                <select
                    className="sg-input sg-select phone-input__country"
                    aria-label={t('phone.country')}
                    value={phone.value.country}
                    disabled={!phone.catalog.data}
                    onChange={(event) => {
                        phone.setCountry(event.target.value);
                        onEdit?.();
                    }}
                >
                    <option value="" disabled>
                        {t('phone.chooseCountry')}
                    </option>
                    {phone.countries.map((entry) => (
                        <option key={entry.id} value={entry.id}>
                            {countryFlag(entry.id)} {language === 'ky' ? entry.nameKy : entry.nameRu}
                        </option>
                    ))}
                </select>
                <div className="sg-input phone-input__number">
                    <span className="phone-input__prefix" aria-hidden="true">
                        {selected?.callingCode}
                    </span>
                    <input
                        className="sg-input"
                        id={id}
                        name={name}
                        type="tel"
                        inputMode="numeric"
                        autoComplete="tel-national"
                        value={phone.value.national}
                        placeholder={selected?.example}
                        disabled={!phone.catalog.data}
                        required={!optional}
                        aria-invalid={!!invalid}
                        aria-describedby={`${id}-hint${invalid ? ` ${id}-error` : ''}`}
                        onChange={(event) => {
                            phone.setNational(event.target.value);
                            onEdit?.();
                        }}
                        onPaste={(event) => {
                            const text = event.clipboardData.getData('text');
                            if (/^(\+|00)/.test(compactPhone(text))) {
                                event.preventDefault();
                                phone.setNational(text, true);
                                onEdit?.();
                            }
                        }}
                    />
                </div>
            </div>
            <p className="sg-hint" id={`${id}-hint`}>
                {t(optional ? 'phone.optionalHint' : 'phone.nationalHint')}
                {selected &&
                    ` ${t('phone.lengthHint', { count: selected.nationalLengths.join(', '), code: selected.callingCode })}`}
            </p>
            {phone.catalog.isError && (
                <p role="alert">
                    {t('phone.catalogError')}{' '}
                    <button
                        type="button"
                        className="sg-btn sg-btn--outline"
                        onClick={() => void phone.catalog.refetch()}
                    >
                        {t('states.retry')}
                    </button>
                </p>
            )}
        </Field>
    );
}

export function PhoneField({ phone }: { phone: ReturnType<typeof usePhone> }) {
    const id = useId();
    return phone.required ? <PhoneInput id={id} phone={phone} /> : null;
}
