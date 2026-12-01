import { RecordHeading } from './RecordHeading';
import { useRef, useState, type FormEvent } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { useSearchParams } from 'react-router';
import { ApiError, request } from '../api';
import { localName, useLanguage } from '../i18n';
import { Action, DateTime, Field, FormError, Modal, State } from '../components/ui';
import type { Person } from '../types';
import { FilterTabs, RecordWorkspace } from './Workspace';
import { Results, useAdmin, useAdminNotice } from './common';

const kinds = ['PARCEL_CATEGORY', 'ANIMAL_TYPE', 'SERVICE_TYPE', 'VEHICLE_TYPE', 'BODY_TYPE'];
const labelKeys: Record<string, string> = {
    PARCEL_CATEGORY: 'parcelCategory',
    ANIMAL_TYPE: 'animalType',
    VEHICLE_TYPE: 'vehicleType',
    BODY_TYPE: 'bodyType',
};
interface Item {
    id: string;
    kind: string;
    code: string;
    nameRu: string;
    nameKy: string;
    active: boolean;
    system: boolean;
    editable: boolean;
    sortOrder: number;
    usageCount: number;
    deletable: boolean;
    updatedAt: string;
    updatedBy: Person | null;
}

export function Catalogs() {
    const { t, language } = useLanguage();
    const client = useQueryClient();
    const [params, setParams] = useSearchParams();
    const kind = kinds.find((value) => value === params.get('kind')) ?? 'PARCEL_CATEGORY';
    const result = useAdmin<Item[]>('catalog', { kind });
    const [editing, setEditing] = useState<Item | 'new' | null>(null);
    const editable = kind === 'PARCEL_CATEGORY' || kind === 'ANIMAL_TYPE';
    const notice = useAdminNotice();
    async function refresh() {
        await Promise.all([
            client.invalidateQueries({ queryKey: ['admin'] }),
            client.invalidateQueries({ queryKey: ['catalog'] }),
        ]);
        notice();
    }
    return (
        <>
            <RecordWorkspace
                tab="catalog"
                items={result.data}
                filters={
                    <>
                        <FilterTabs
                            label={t('catalogs.kind')}
                            value={kind}
                            options={kinds.map((k) => [k, t('admin.kinds.' + k)])}
                            onChange={(value) => {
                                setEditing(null);
                                setParams({ tab: 'catalog', kind: value }, { replace: true });
                            }}
                        />
                        {editable && (
                            <button
                                type="button"
                                className="sg-btn sg-btn--outline"
                                onClick={() => setEditing('new')}
                            >
                                {t('catalogs.add')}
                            </button>
                        )}
                    </>
                }
                row={(item) => ({
                    id: item.id,
                    title: localName(
                        item,
                        language,
                        labelKeys[item.kind] && `${labelKeys[item.kind]}.${item.code}`,
                    ),
                    meta: item.code,
                    value: t(item.active ? 'catalogs.active' : 'catalogs.inactive'),
                    icon: 'catalog',
                })}
                listState={<Results result={result}>{() => <State state="empty" />}</Results>}
                detail={(_, item) =>
                    item ? (
                        <article className="sg-card integration-card">
                            <RecordHeading
                                kind="catalog"
                                icon="catalog"
                                reference={t('catalogs.codeValue') + ' · ' + item.code}
                                title={localName(
                                    item,
                                    language,
                                    labelKeys[item.kind] && `${labelKeys[item.kind]}.${item.code}`,
                                )}
                            />
                            <p>
                                <span className="sg-chip">
                                    {t(item.active ? 'catalogs.active' : 'catalogs.inactive')}
                                </span>{' '}
                                {item.system && <span className="sg-chip">{t('catalogs.system')}</span>}
                            </p>
                            <p>{t('catalogs.usage', { count: item.usageCount })}</p>
                            <p className="sg-muted">
                                {t('adminSettings.updated')} <DateTime value={item.updatedAt} />
                                {item.updatedBy && ` · ${item.updatedBy.name}`}
                            </p>
                            {item.editable && (
                                <div className="integration-row">
                                    <button
                                        className="sg-btn sg-btn--outline"
                                        onClick={() => setEditing(item)}
                                    >
                                        {t('adminSettings.edit')}
                                    </button>
                                    {item.deletable ? (
                                        <Action
                                            label="adminSettings.delete"
                                            confirm="catalogs.deleteTitle"
                                            confirmDetails={
                                                <p>
                                                    {localName(
                                                        item,
                                                        language,
                                                        labelKeys[item.kind] &&
                                                            `${labelKeys[item.kind]}.${item.code}`,
                                                    )}
                                                </p>
                                            }
                                            action={async () => {
                                                await request(`/api/admin/catalog/${item.id}`, {
                                                    method: 'DELETE',
                                                });
                                                await refresh();
                                            }}
                                        />
                                    ) : (
                                        <span className="sg-hint">{t('catalogs.cannotDelete')}</span>
                                    )}
                                </div>
                            )}
                            <p className="sg-hint">
                                {t(editable ? 'catalogs.editHint' : 'catalogs.readOnly')}
                            </p>
                        </article>
                    ) : (
                        <p>{t('adminWorkspace.absent')}</p>
                    )
                }
            />
            {editing && (
                <CatalogEditor
                    key={editing === 'new' ? kind : editing.id}
                    kind={kind}
                    item={editing === 'new' ? undefined : editing}
                    onClose={() => setEditing(null)}
                    onSaved={refresh}
                />
            )}
        </>
    );
}

function CatalogEditor({
    kind,
    item,
    onClose,
    onSaved,
}: {
    kind: string;
    item?: Item;
    onClose: () => void;
    onSaved: () => Promise<void>;
}) {
    const { t } = useLanguage();
    const [values, setValues] = useState({
        code: item?.code ?? '',
        nameRu: item?.nameRu ?? '',
        nameKy: item?.nameKy ?? '',
        sortOrder: String(item?.sortOrder ?? 0),
        active: item?.active ?? true,
    });
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const [errors, setErrors] = useState<Record<string, string>>({});
    const lock = useRef(false);
    async function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (lock.current) return;
        const invalid: Record<string, string> = {};
        const code = values.code.trim().toUpperCase();
        if (!item && !/^[A-Z][A-Z0-9_]{1,29}$/.test(code)) invalid.code = 'catalog_code';
        for (const name of ['nameRu', 'nameKy'] as const)
            if (!values[name].trim()) invalid[name] = 'required';
        if (!/^\d{1,4}$/.test(values.sortOrder)) invalid.sortOrder = 'out_of_range';
        setErrors(invalid);
        setError(undefined);
        if (Object.keys(invalid).length) return;
        lock.current = true;
        setBusy(true);
        try {
            await request(item ? `/api/admin/catalog/${item.id}` : '/api/admin/catalog', {
                method: item ? 'PATCH' : 'POST',
                body: {
                    ...(!item && { kind, code }),
                    nameRu: values.nameRu.trim(),
                    nameKy: values.nameKy.trim(),
                    sortOrder: Number(values.sortOrder),
                    active: values.active,
                },
            });
            await onSaved();
            onClose();
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError) setErrors(caught.fieldErrors);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <Modal title={item ? 'catalogs.edit' : 'catalogs.add'} dismissible={!busy} onClose={onClose}>
            <form className="sg-form admin-settings-form" noValidate onSubmit={submit}>
                {(['code', 'nameRu', 'nameKy', 'sortOrder'] as const).map((name) => (
                    <Field
                        key={name}
                        id={`catalog-${name}`}
                        name={name}
                        label={`catalogs.${name}`}
                        error={errors[name]}
                        hint={name === 'code' ? 'catalogs.codeHint' : undefined}
                    >
                        <input
                            id={`catalog-${name}`}
                            className="sg-input"
                            value={values[name]}
                            disabled={busy || (name === 'code' && !!item)}
                            required
                            maxLength={name === 'code' ? 30 : name === 'sortOrder' ? 4 : 100}
                            inputMode={name === 'sortOrder' ? 'numeric' : undefined}
                            aria-invalid={!!errors[name]}
                            onChange={(event) => setValues({ ...values, [name]: event.target.value })}
                        />
                    </Field>
                ))}
                <label className="sg-check">
                    <input
                        type="checkbox"
                        checked={values.active}
                        disabled={busy}
                        onChange={(event) => setValues({ ...values, active: event.target.checked })}
                    />
                    <span>{t('catalogs.active')}</span>
                </label>
                <p className="sg-hint">{t('catalogs.disableHint')}</p>
                <FormError error={error} />
                <button className="sg-btn sg-btn--primary" disabled={busy}>
                    {t('adminSettings.save')}
                </button>
            </form>
        </Modal>
    );
}
