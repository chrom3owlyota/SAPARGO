import { RecipientChoice } from './RecipientChoice';
import { useId, useRef, useState, type FormEvent } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { normalizeName } from '../accountRules';
import type { AnimalRecipient, AnimalRecipientType } from '../types';
import { Field, FormError, State } from './ui';
import { PhoneInput, usePhoneNumber } from './PhoneField';
import { Panel } from '../publications/actions';
import '../styles/animal-recipient.css';

const recipientNamePattern = /^\p{L}[\p{L}\p{M}]*(?:(?:\p{Zs}+|[-'’\u2010\u2011])\p{L}[\p{L}\p{M}]*)*$/u;

export function useAnimalRecipient(initial?: AnimalRecipient) {
    const [type, setType] = useState<AnimalRecipientType>(initial?.type || 'SENDER');
    const [name, setName] = useState(initial?.name || '');
    const [handoverComment, setComment] = useState(initial?.handoverComment || '');
    const phone = usePhoneNumber(initial?.phone || '');
    const [dirty, setDirty] = useState(false);
    function collect() {
        const errors: Record<string, string> = {};
        const normalizedName = normalizeName(name);
        if (type === 'OTHER') {
            if (!normalizedName) errors['recipient.name'] = 'required';
            else if (normalizedName.length > 100) errors['recipient.name'] = 'too_long';
            else if (!recipientNamePattern.test(normalizedName)) errors['recipient.name'] = 'invalid';
            const invalid = phone.validationError();
            if (invalid) errors['recipient.phone'] = invalid;
        }
        if (handoverComment.trim().length > 1000) errors['recipient.handoverComment'] = 'too_long';
        return {
            errors,
            body: {
                type,
                name: type === 'OTHER' ? normalizedName : null,
                phone: type === 'OTHER' ? phone.body.phone : null,
                phoneCountry: type === 'OTHER' ? phone.body.phoneCountry : null,
                handoverComment: handoverComment.trim() || null,
            },
        };
    }
    return {
        type,
        setType: (value: AnimalRecipientType) => {
            setDirty(true);
            setType(value);
        },
        name,
        setName: (value: string) => {
            setDirty(true);
            setName(value);
        },
        handoverComment,
        setComment: (value: string) => {
            setDirty(true);
            setComment(value);
        },
        phone,
        collect,
        dirty,
        touch: () => setDirty(true),
    };
}

export function AnimalRecipientFields({
    recipient,
    errors,
    setErrors,
    prefix = 'animalRecipient',
}: {
    prefix?: string;
    recipient: ReturnType<typeof useAnimalRecipient>;
    errors: Record<string, string>;
    setErrors: React.Dispatch<React.SetStateAction<Record<string, string>>>;
}) {
    const { t } = useLanguage();
    const id = useId();
    function clearErrors(...fields: string[]) {
        setErrors((current) => {
            if (!fields.some((field) => field in current)) return current;
            const next = { ...current };
            for (const field of fields) delete next[field];
            return next;
        });
    }
    return (
        <fieldset
            className={`sg-form animal-recipient-fields${prefix === 'deliveryRecipient' ? ' delivery-recipient-fields' : ''}`}
        >
            <legend className="sg-label">{t(`${prefix}.title`)}</legend>
            <p className="sg-hint">{t(`${prefix}.editHint`)}</p>
            <Field
                id={`${id}-type`}
                name="recipient.type"
                label={`${prefix}.who`}
                error={errors['recipient.type']}
            >
                <RecipientChoice
                    id={`${id}-type`}
                    value={recipient.type}
                    prefix={prefix}
                    invalid={!!errors['recipient.type']}
                    onChange={(value) => {
                        recipient.setType(value);
                        clearErrors(
                            'recipient.type',
                            'recipient.name',
                            'recipient.phone',
                            'recipient.phoneCountry',
                        );
                    }}
                />
            </Field>
            {recipient.type === 'OTHER' && (
                <>
                    <Field
                        id={`${id}-name`}
                        name="recipient.name"
                        label={`${prefix}.name`}
                        error={errors['recipient.name']}
                    >
                        <input
                            id={`${id}-name`}
                            className="sg-input"
                            name="recipient.name"
                            type="text"
                            autoComplete="off"
                            value={recipient.name}
                            required
                            aria-invalid={!!errors['recipient.name']}
                            aria-describedby={errors['recipient.name'] ? `${id}-name-error` : undefined}
                            onChange={(event) => {
                                recipient.setName(event.target.value);
                                clearErrors('recipient.name');
                            }}
                        />
                    </Field>
                    <PhoneInput
                        id={`${id}-phone`}
                        name="recipient.phone"
                        label={`${prefix}.phone`}
                        phone={recipient.phone}
                        error={errors['recipient.phone'] || errors['recipient.phoneCountry']}
                        onEdit={() => {
                            recipient.touch();
                            clearErrors('recipient.phone', 'recipient.phoneCountry');
                        }}
                    />
                </>
            )}
            <Field
                id={`${id}-comment`}
                name="recipient.handoverComment"
                label={`${prefix}.comment`}
                error={errors['recipient.handoverComment']}
            >
                <textarea
                    id={`${id}-comment`}
                    className="sg-textarea"
                    name="recipient.handoverComment"
                    maxLength={1000}
                    value={recipient.handoverComment}
                    aria-invalid={!!errors['recipient.handoverComment']}
                    aria-describedby={`${id}-comment-counter${errors['recipient.handoverComment'] ? ` ${id}-comment-error` : ''}`}
                    onChange={(event) => {
                        recipient.setComment(event.target.value);
                        clearErrors('recipient.handoverComment');
                    }}
                />
                <p className="sg-hint create-counter" id={`${id}-comment-counter`}>
                    {t('create.counter', { count: recipient.handoverComment.length, max: 1000 })}
                </p>
            </Field>
        </fieldset>
    );
}

export function AnimalRecipientDetails({
    recipient,
    prefix = 'animalRecipient',
}: {
    recipient: AnimalRecipient;
    prefix?: string;
}) {
    const { t } = useLanguage();
    if (!recipient.type) return <p className="sg-hint">{t(`${prefix}.unspecified`)}</p>;
    return (
        <dl className="details-info">
            <div className="details-info__row">
                <dt>{t(`${prefix}.who`)}</dt>
                <dd>{t(`${prefix}.${recipient.type === 'SENDER' ? 'sender' : 'other'}`)}</dd>
            </div>
            <div className="details-info__row">
                <dt>{t(`${prefix}.name`)}</dt>
                <dd>{recipient.name}</dd>
            </div>
            <div className="details-info__row">
                <dt>{t(`${prefix}.phone`)}</dt>
                <dd>
                    {recipient.phone && /^\+[1-9]\d{7,14}$/.test(recipient.phone) ? (
                        <a href={`tel:${recipient.phone}`}>{recipient.phone}</a>
                    ) : (
                        recipient.phone
                    )}
                </dd>
            </div>
            {recipient.handoverComment && (
                <div className="details-info__row">
                    <dt>{t(`${prefix}.comment`)}</dt>
                    <dd className="details-comment">{recipient.handoverComment}</dd>
                </div>
            )}
        </dl>
    );
}

function RecipientEditor({
    id,
    initial,
    onSaved,
    onCancel,
    endpoint,
    prefix,
}: {
    id: string;
    initial: AnimalRecipient;
    endpoint: string;
    prefix: string;
    onSaved: (value: AnimalRecipient) => void;
    onCancel: () => void;
}) {
    const { t } = useLanguage();
    const recipient = useAnimalRecipient(initial);
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current) return;
        const result = recipient.collect();
        setErrors(result.errors);
        setError(undefined);
        if (Object.keys(result.errors).length) return;
        lock.current = true;
        setBusy(true);
        try {
            onSaved(
                await request<AnimalRecipient>(`/api/${endpoint}/${id}/recipient`, {
                    method: 'PATCH',
                    body: { recipient: result.body },
                }),
            );
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError) setErrors(caught.fieldErrors);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <form className="sg-form" noValidate onSubmit={submit}>
            <FormError error={error} fieldErrors={errors} />
            <fieldset className="animal-recipient-fields sg-form" disabled={busy}>
                <AnimalRecipientFields
                    recipient={recipient}
                    errors={errors}
                    setErrors={setErrors}
                    prefix={prefix}
                />
                <button className="sg-btn sg-btn--primary" type="submit">
                    {t(`${prefix}.save`)}
                </button>{' '}
                <button className="sg-btn sg-btn--outline" type="button" onClick={onCancel}>
                    {t('common.cancel')}
                </button>
            </fieldset>
        </form>
    );
}

export function AnimalRecipientPanel({
    id,
    endpoint = 'animal-requests',
    prefix = 'animalRecipient',
}: {
    id: string;
    endpoint?: string;
    prefix?: string;
}) {
    const { account } = useSession();
    const { t } = useLanguage();
    const client = useQueryClient();
    const [editing, setEditing] = useState(false);
    const [saved, setSaved] = useState(false);
    const key = ['animal-recipient', account?.id, id, endpoint];
    const data = useQuery({
        queryKey: key,
        queryFn: () => request<AnimalRecipient>(`/api/${endpoint}/${id}/recipient`),
        enabled: !!account,
        retry: false,
        staleTime: 0,
        gcTime: 0,
    });
    return (
        <Panel title={`${prefix}.title`}>
            {data.isPending ? (
                <State />
            ) : data.isError ? (
                <State state="error" retry={() => void data.refetch()} />
            ) : editing && data.data.editable ? (
                <RecipientEditor
                    key={id}
                    id={id}
                    initial={data.data}
                    endpoint={endpoint}
                    prefix={prefix}
                    onCancel={() => setEditing(false)}
                    onSaved={(value) => {
                        client.setQueryData(key, value);
                        void client.invalidateQueries({ queryKey: ['contacts'] });
                        setEditing(false);
                        setSaved(true);
                    }}
                />
            ) : (
                <>
                    <AnimalRecipientDetails recipient={data.data} prefix={prefix} />
                    <p className="sg-hint">{t(`${prefix}.${data.data.editable ? 'editHint' : 'locked'}`)}</p>
                    {data.data.editable && (
                        <button
                            className="sg-btn sg-btn--outline"
                            onClick={() => {
                                setEditing(true);
                                setSaved(false);
                            }}
                        >
                            {t(`${prefix}.edit`)}
                        </button>
                    )}
                    {saved && <p role="status">{t(`${prefix}.saved`)}</p>}
                </>
            )}
        </Panel>
    );
}