import { useId, useState, type FormEvent } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { Field, FormError, State } from '../components/ui';
import { useLanguage } from '../i18n';
import { MAX_ANIMAL_COUNT, normalizeTelegram, validAnimalCount } from './contactFields';

type FieldName = 'animalCount' | 'telegramContact';

export function PublicationInput({
    name,
    value,
    onChange,
    error,
}: {
    name: FieldName;
    value: string;
    onChange: (value: string) => void;
    error?: string;
}) {
    const id = useId();
    const count = name === 'animalCount';
    return (
        <Field
            id={id}
            name={name}
            label={count ? 'future.animals.count' : 'fields.telegramContact'}
            hint={count ? 'publicationFields.countHint' : 'publicationFields.telegramHint'}
            error={error}
        >
            <input
                id={id}
                className="sg-input"
                name={name}
                type={count ? 'number' : 'text'}
                value={value}
                min={count ? 1 : undefined}
                max={count ? MAX_ANIMAL_COUNT : undefined}
                step={count ? 1 : undefined}
                maxLength={count ? undefined : 100}
                aria-invalid={!!error}
                aria-describedby={error ? id + '-error' : undefined}
                onChange={(e) => onChange(e.target.value)}
            />
        </Field>
    );
}

export function OwnerTelegram({ id, ownerId, editable }: { id: string; ownerId: string; editable: boolean }) {
    const key = ['ride-telegram', ownerId, id];
    const path = '/api/ride-requests/' + id + '/telegram-contact';
    const client = useQueryClient();
    const result = useQuery({
        queryKey: key,
        queryFn: ({ signal }) => request<{ telegramContact: string }>(path, { signal }),
        gcTime: 0,
        retry: false,
    });
    if (result.isPending) return <State />;
    if (result.isError) return <State state="error" retry={() => void result.refetch()} />;
    return (
        <>
            <span>{result.data.telegramContact}</span>
            {editable && (
                <OwnerFieldEditor
                    name="telegramContact"
                    initial={result.data.telegramContact}
                    path={path}
                    onSaved={(v) => client.setQueryData(key, { telegramContact: v })}
                />
            )}
        </>
    );
}

export function OwnerFieldEditor({
    name,
    initial,
    path,
    onSaved,
}: {
    name: FieldName;
    initial: string;
    path: string;
    onSaved?: (value: string) => void;
}) {
    const { t } = useLanguage();
    const client = useQueryClient();
    const [value, setValue] = useState<string | null>(null);
    const [invalid, setInvalid] = useState('');
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState(false);
    if (value === null)
        return (
            <button
                type="button"
                className="sg-btn sg-btn--outline"
                onClick={() => {
                    setValue(initial);
                    setInvalid('');
                    setError(undefined);
                }}
            >
                {t(name === 'animalCount' ? 'publicationFields.editCount' : 'publicationFields.editTelegram')}
            </button>
        );

    async function save(event: FormEvent) {
        event.preventDefault();
        if (busy || value === null) return;
        const count = name === 'animalCount';
        const normalized = count ? value : normalizeTelegram(value);
        if (count ? !validAnimalCount(value) : !normalized) {
            setInvalid(count ? 'out_of_range' : 'invalid');
            return;
        }
        setBusy(true);
        setError(undefined);
        try {
            await request(path, { method: 'PATCH', body: { [name]: count ? Number(value) : normalized } });
            onSaved?.(normalized);
            await client.invalidateQueries({
                predicate: (q) =>
                    ['publication', 'contacts', 'my', 'orders', 'feed', 'search'].includes(
                        String(q.queryKey[0]),
                    ),
            });
            setValue(null);
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError) setInvalid(caught.fieldErrors[name] || '');
        } finally {
            setBusy(false);
        }
    }
    return (
        <form className="sg-form" onSubmit={save} noValidate>
            <PublicationInput
                name={name}
                value={value}
                onChange={(v) => {
                    setValue(v);
                    setInvalid('');
                    setError(undefined);
                }}
                error={invalid}
            />
            <FormError error={error} />
            <div className="review-pages">
                <button type="submit" className="sg-btn sg-btn--primary" disabled={busy}>
                    {t('common.save')}
                </button>
                <button
                    type="button"
                    className="sg-btn sg-btn--outline"
                    disabled={busy}
                    onClick={() => setValue(null)}
                >
                    {t('common.cancel')}
                </button>
            </div>
        </form>
    );
}
