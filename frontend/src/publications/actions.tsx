import { ItemSizeFields } from '../components/ItemSizeFields';
import { AnimalRecipientFields, useAnimalRecipient } from '../components/AnimalRecipient';
import { blankSize, collectSize, dimensionLabel } from './itemSize';
import { DateInput } from '../components/DateInput';
import { priceError, priceLimit } from './prices';
import { PriceControl } from '../components/PriceControl';
import { useQueryClient } from '@tanstack/react-query';
import { useId, useRef, useState, type FormEvent, type ReactNode } from 'react';
import { Link } from 'react-router';
import { ApiError, request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { Avatar, DateTime, Field, FormError, Icon } from '../components/ui';
import { PhoneField, usePhone } from '../components/PhoneField';
import type { Person } from '../types';
import { usePublicProfileLink } from '../navigation/profileReturn';

export function useOrderAction() {
    const client = useQueryClient();
    return async (path: string, body?: unknown, method = 'POST') => {
        try {
            return await request(path, { method, body });
        } finally {
            client.removeQueries({ queryKey: ['contacts'] });
            await client.invalidateQueries({ predicate: (entry) => entry.queryKey[0] !== 'account' });
        }
    };
}
export function Panel({
    title,
    count,
    children,
    collapsible = false,
}: {
    title?: string;
    count?: number;
    children: ReactNode;
    collapsible?: boolean;
}) {
    const { t } = useLanguage();
    if (collapsible && title) {
        return (
            <details className="sg-card details-request-panel">
                <summary>
                    <span>{t(title)}</span>
                    {count !== undefined && <span className="details-request-panel__count">{count}</span>}
                    <Icon name="chevron-down" />
                </summary>
                <div
                    className="details-request-panel__scroll"
                    role="region"
                    aria-label={t(title)}
                    tabIndex={0}
                >
                    {children}
                </div>
            </details>
        );
    }
    return (
        <section className="sg-card details-panel">
            {title && (
                <h2 className="details-panel__title">
                    {t(title, count === undefined ? undefined : { count })}
                </h2>
            )}
            {children}
        </section>
    );
}

export function PersonLink({ person }: { person: Person }) {
    const profileLink = usePublicProfileLink();
    return (
        <Link className="details-person sg-inline-action" to={profileLink(person.id)}>
            <Avatar name={person.name} userId={person.id} />
            <strong>{person.name}</strong>
            <Icon name="chevron-right" size={18} />
        </Link>
    );
}
export function RolePrompt({ driver = false }: { driver?: boolean }) {
    const { account, isAdmin, setRole } = useSession();
    const { t } = useLanguage();
    if (isAdmin) return null;
    return driver && !account?.vehicle ? (
        <Link className="sg-btn sg-btn--primary" to="/profile.html#vehicle">
            {t('profileUi.becomeDriver')}
        </Link>
    ) : (
        <button className="sg-btn sg-btn--outline" onClick={() => setRole(driver ? 'driver' : 'client')}>
            {t(`shell.${driver ? 'driver' : 'client'}`)}
        </button>
    );
}
export interface ActionField {
    name: string;
    label: string;
    type?: 'number' | 'price' | 'textarea' | 'datetime-local';
    priceType?: Parameters<typeof priceLimit>[0];
    initial?: string;
    optional?: boolean;
    validate?: (value: string) => string;
}
export function ActionForm({
    fields,
    label,
    submit,
    needsPhone = false,
    shipment = false,
}: {
    fields: ActionField[];
    label: string;
    submit: (values: Record<string, unknown>) => Promise<unknown>;
    shipment?: boolean;
    needsPhone?: boolean;
}) {
    const { t, language } = useLanguage();
    const [values, setValues] = useState<Record<string, string>>(() =>
        Object.fromEntries(fields.map((field) => [field.name, field.initial || ''])),
    );
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const [errors, setErrors] = useState<Record<string, string>>({});
    const phone = usePhone();
    const formId = useId();
    const [size, setSize] = useState(blankSize);
    const recipient = useAnimalRecipient();
    const submitting = useRef(false);
    async function send(event: FormEvent) {
        event.preventDefault();
        if (submitting.current) return;
        const invalid: Record<string, string> = {};
        for (const field of fields) {
            const value = values[field.name].trim();
            const problem =
                field.type === 'price'
                    ? priceError(value, priceLimit(field.priceType ?? 'trip'))
                    : !value && !field.optional
                      ? 'required'
                      : field.validate?.(value);
            if (problem) invalid[field.name] = problem;
        }
        const parcelSize = collectSize(size);
        const receiver = recipient.collect();
        if (shipment) Object.assign(invalid, parcelSize.errors, receiver.errors);
        const phoneValid = !needsPhone || phone.validate();
        setErrors(invalid);
        setError(undefined);
        if (Object.keys(invalid).length || !phoneValid) return;
        submitting.current = true;
        setBusy(true);
        try {
            if (needsPhone) await phone.save();
            await submit({
                ...Object.fromEntries(Object.entries(values).map(([key, value]) => [key, value.trim()])),
                ...(shipment ? { size: parcelSize.size, recipient: receiver.body } : {}),
            });
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError) setErrors(caught.fieldErrors);
        } finally {
            submitting.current = false;
            setBusy(false);
        }
    }
    return (
        <form className="sg-form details-inline-form" onSubmit={send} noValidate>
            <FormError error={error} />
            {fields.map((field) =>
                field.type === 'price' ? (
                    <PriceControl
                        limit={priceLimit(field.priceType ?? 'trip')}
                        key={field.name}
                        id={`${formId}-${field.name}`}
                        name={field.name}
                        label={field.label}
                        value={values[field.name]}
                        error={errors[field.name]}
                        onChange={(value) => {
                            setValues((previous) => ({ ...previous, [field.name]: value }));
                            setErrors((previous) => ({ ...previous, [field.name]: '' }));
                        }}
                    />
                ) : (
                    <Field
                        key={field.name}
                        id={`${formId}-${field.name}`}
                        name={field.name}
                        label={field.label}
                        error={errors[field.name]}
                    >
                        {field.type === 'textarea' ? (
                            <textarea
                                className="sg-textarea"
                                id={`${formId}-${field.name}`}
                                maxLength={1000}
                                value={values[field.name]}
                                onChange={(event) =>
                                    setValues({ ...values, [field.name]: event.target.value })
                                }
                            />
                        ) : field.type === 'datetime-local' ? (
                            <DateInput
                                id={`${formId}-${field.name}`}
                                value={values[field.name]}
                                error={errors[field.name]}
                                required={!field.optional}
                                onError={(problem) =>
                                    setErrors((previous) => ({ ...previous, [field.name]: problem }))
                                }
                                withTime
                                notPast
                                onChange={(value) => setValues({ ...values, [field.name]: value })}
                            />
                        ) : (
                            <input
                                className="sg-input"
                                id={`${formId}-${field.name}`}
                                type={field.type || 'number'}
                                min="0"
                                step="any"
                                value={values[field.name]}
                                onChange={(event) =>
                                    setValues({ ...values, [field.name]: event.target.value })
                                }
                            />
                        )}
                    </Field>
                ),
            )}
            {shipment && (
                <>
                    <ItemSizeFields
                        id={`${formId}-size`}
                        value={size}
                        errors={errors}
                        onChange={(name, value) => {
                            setSize((previous) => ({ ...previous, [name]: value }));
                            setErrors((previous) => {
                                const next = { ...previous };
                                delete next[`size.${name}`];
                                return next;
                            });
                        }}
                    />
                    {dimensionLabel(size, language) && (
                        <p className="sg-hint">{dimensionLabel(size, language)}</p>
                    )}
                    <AnimalRecipientFields
                        recipient={recipient}
                        errors={errors}
                        setErrors={setErrors}
                        prefix="deliveryRecipient"
                    />
                </>
            )}
            {needsPhone && <PhoneField phone={phone} />}
            <button type="submit" className="sg-btn sg-btn--primary" disabled={busy}>
                {t(label)}
            </button>
        </form>
    );
}
export const departed = (value?: string | null) => !value || Date.parse(value) <= Date.now();
export function CompletionWait({ at }: { at?: string | null }) {
    const { t } = useLanguage();
    return (
        <p className="sg-hint" role="note">
            {t('details.manage.completeAfter')} {at && <DateTime value={at} />}
        </p>
    );
}
