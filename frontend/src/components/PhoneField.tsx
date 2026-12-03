import { useId, useLayoutEffect, useRef, useState, type ChangeEvent } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { useSession } from '../session';
import { localName, useLanguage } from '../i18n';
import type { Account } from '../types';
import {
    acceptsPhone,
    compactPhone,
    formatNationalPhone,
    phoneError,
    splitPhone,
    type PhoneCountry,
    type PhoneValue,
} from '../phone';
import { Field, Icon } from './ui';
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
    label = 'phone.label',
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
    const regions = language === 'en' ? new Intl.DisplayNames(['en'], { type: 'region' }) : null;
    const countryName = (entry: { id: string; nameRu: string; nameKy: string }) =>
        regions?.of(entry.id) ?? localName(entry, language);
    const national = formatNationalPhone(phone.value.national, selected?.id);
    const invalid = error || phone.error;
    const numberInput = useRef<HTMLInputElement>(null);
    const pendingCaret = useRef<number | null>(null);
    const hint = optional
        ? t('phone.optionalHint')
        : selected
          ? t('phone.lengthHint', { count: selected.nationalLengths.join(', '), code: selected.callingCode })
          : t('phone.nationalHint');

    useLayoutEffect(() => {
        const offset = pendingCaret.current;
        pendingCaret.current = null;
        const input = numberInput.current;
        if (offset === null || !input || document.activeElement !== input) return;
        let remaining = offset;
        let position = 0;
        while (remaining > 0 && position < input.value.length) {
            if (compactPhone(input.value[position])) remaining--;
            position++;
        }
        input.setSelectionRange(position, position);
    });

    function changeNumber(event: ChangeEvent<HTMLInputElement>) {
        const input = event.currentTarget;
        let value = input.value;
        let offset = compactPhone(value.slice(0, input.selectionStart ?? value.length)).length;
        const inputType = (event.nativeEvent as InputEvent).inputType;
        if (
            national !== phone.value.national &&
            compactPhone(value) === phone.value.national &&
            (inputType === 'deleteContentBackward' || inputType === 'deleteContentForward')
        ) {
            // A generated space was deleted. Remove the adjacent digit in the same direction.
            if (inputType === 'deleteContentBackward') offset--;
            value = phone.value.national.slice(0, offset) + phone.value.national.slice(offset + 1);
        }
        pendingCaret.current = offset;
        phone.setNational(value);
        onEdit?.();
    }

    return (
        <Field id={id} name={name} label={label} error={invalid} className="phone-field">
            <div className="phone-input">
                <div className="phone-input__country-row">
                    {selected && (
                        <span className="phone-input__flag" aria-hidden="true">
                            {countryFlag(selected.id)}
                        </span>
                    )}
                    <span className="phone-input__country-text" aria-hidden="true">
                        <span>{t('phone.country')}</span>
                        <strong>{selected ? countryName(selected) : t('phone.chooseCountry')}</strong>
                    </span>
                    <Icon name="chevron-right" size={18} />
                    <select
                        className="phone-input__country"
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
                                {countryFlag(entry.id)} {countryName(entry)}
                            </option>
                        ))}
                    </select>
                </div>
                <label className="phone-input__number" htmlFor={id}>
                    {selected && (
                        <span className="phone-input__prefix" id={`${id}-prefix`} aria-hidden="true">
                            {selected.callingCode}
                        </span>
                    )}
                    <input
                        className="phone-input__national"
                        ref={numberInput}
                        id={id}
                        name={name}
                        type="tel"
                        inputMode="numeric"
                        autoComplete="tel-national"
                        value={national}
                        placeholder={selected && formatNationalPhone(selected.example, selected.id)}
                        disabled={!phone.catalog.data}
                        required={!optional}
                        aria-invalid={!!invalid}
                        aria-describedby={`${selected ? `${id}-prefix ` : ''}${id}-hint${invalid ? ` ${id}-error` : ''}`}
                        onChange={changeNumber}
                        onPaste={(event) => {
                            const text = event.clipboardData.getData('text');
                            if (/^(\+|00)/.test(compactPhone(text))) {
                                event.preventDefault();
                                phone.setNational(text, true);
                                onEdit?.();
                            }
                        }}
                    />
                </label>
            </div>
            <p className="sg-hint" id={`${id}-hint`}>
                {hint}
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
