import { RecordHeading } from './RecordHeading';
import { useRef, useState, type FormEvent } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { useLocation, useNavigate } from 'react-router';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { Action, DateTime, Field, FormError, State } from '../components/ui';
import { useCatalogLabel, useCatalogOptions } from '../components/Catalog';
import { Results, useAdmin, useAdminNotice, useListParams } from './common';

import { FilterTabs, RecordWorkspace } from './Workspace';
const scopes = ['GENERAL', 'SERVICE', 'VEHICLE'] as const;
const services = ['PASSENGER', 'PARCEL', 'CARGO', 'ANIMALS', 'PARCEL_ORDER', 'RIDE', 'FREE_TRANSPORT'];
type Scope = (typeof scopes)[number];
const categoryPrefix = 'category:';
const targetOf = (setting: Setting) =>
    setting.serviceCategory
        ? categoryPrefix + setting.serviceCategory
        : (setting.serviceType ?? setting.vehicleType ?? '');
interface Setting {
    id: string;
    scope: Scope;
    serviceType: string | null;
    serviceCategory?: string | null;
    vehicleType: string | null;
    enabled: boolean;
    percent: number | null;
    updatedAt: string;
}

export function Commissions() {
    const { t } = useLanguage();
    const vehicleLabel = useCatalogLabel('VEHICLE_TYPE');
    const serviceLabel = useCatalogLabel('SERVICE_CATEGORY');
    const client = useQueryClient();
    const result = useAdmin<Setting[]>('commissions');
    const { params, update } = useListParams('', ['id']);
    const scope = scopes.find((value) => value === params.get('scope')) || '';
    const navigate = useNavigate();
    const location = useLocation();
    const notice = useAdminNotice();
    async function refresh() {
        await client.invalidateQueries({ queryKey: ['admin'] });
        notice();
    }
    function title(item: Setting) {
        if (item.vehicleType) return vehicleLabel(item.vehicleType);
        if (item.serviceCategory) return serviceLabel(item.serviceCategory);
        return t(item.serviceType ? 'admin.kinds.' + item.serviceType : 'commissions.scopes.GENERAL');
    }
    return (
        <RecordWorkspace
            tab="commissions"
            items={result.data?.filter((s) => !scope || s.scope === scope)}
            filters={
                <>
                    <FilterTabs
                        label={t('commissions.scope')}
                        value={scope}
                        onChange={(v) => update('scope', v)}
                        options={[
                            ['', t('admin.all')],
                            ...scopes.map((v) => [v, t('commissions.scopes.' + v)] as const),
                        ]}
                    />
                    <button
                        type="button"
                        className="sg-btn sg-btn--outline"
                        onClick={() => update('id', 'new')}
                    >
                        {t('commissions.add')}
                    </button>
                </>
            }
            row={(item) => ({
                id: item.id,
                title: title(item),
                meta: t('commissions.scopes.' + item.scope),
                value: item.enabled ? item.percent + '%' : t('commissions.disabled'),
                icon: 'percent',
            })}
            listState={
                <Results result={result}>{() => <State state="empty" title="commissions.notSet" />}</Results>
            }
            detail={(id, item) =>
                item || id === 'new' ? (
                    <article className="sg-card integration-card">
                        <RecordHeading
                            kind="commissions"
                            icon="percent"
                            reference={item && 'ID ' + item.id}
                            title={item ? title(item) : t('commissions.add')}
                        />
                        {item && (
                            <p>
                                {t('commissions.scopes.' + item.scope)} · <DateTime value={item.updatedAt} />
                            </p>
                        )}
                        <CommissionEditor
                            key={id}
                            item={item}
                            initialScope={item?.scope || scope || 'GENERAL'}
                            settings={result.data || []}
                            onSaved={async (saved) => {
                                await refresh();
                                if (item) return;
                                const next = new URLSearchParams(window.location.search);
                                if (next.get('tab') !== 'commissions' || next.get('id') !== 'new') return;
                                if (next.get('scope')) next.set('scope', saved.scope);
                                next.set('id', saved.id);
                                void navigate(
                                    { search: next.toString() },
                                    { replace: true, state: location.state },
                                );
                            }}
                        />
                        <p className="sg-hint">{t('commissions.priority')}</p>
                        <p className="sg-hint">{t('commissions.statesHint')}</p>
                        {item && (
                            <Action
                                label="adminSettings.delete"
                                confirm="commissions.deleteTitle"
                                confirmDetails={<p>{t('commissions.deleteHint')}</p>}
                                action={async () => {
                                    await request('/api/admin/commissions/' + item.id, { method: 'DELETE' });
                                    await refresh();
                                    update('id', '');
                                }}
                            />
                        )}
                    </article>
                ) : (
                    <p>{t('adminWorkspace.absent')}</p>
                )
            }
        />
    );
}
function CommissionEditor({
    item,
    initialScope,
    settings,
    onSaved,
}: {
    item?: Setting;
    initialScope: Scope;
    settings: Setting[];
    onSaved: (setting: Setting) => Promise<void>;
}) {
    const { t } = useLanguage();
    const [scope, setScope] = useState<Scope>(initialScope);
    const [target, setTarget] = useState(item ? targetOf(item) : '');
    const [enabled, setEnabled] = useState(item?.enabled ?? true);
    const [percent, setPercent] = useState(String(item?.percent ?? ''));
    const [error, setError] = useState<unknown>();
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    const vehicleOptions = useCatalogOptions(
        'VEHICLE_TYPE',
        undefined,
        item?.vehicleType ?? undefined,
    ).options;
    const categoryOptions = useCatalogOptions(
        'SERVICE_CATEGORY',
        undefined,
        item?.serviceCategory ?? undefined,
    ).options;
    const options =
        scope === 'SERVICE'
            ? [
                  ...services.map((value) => [value, t('admin.kinds.' + value)] as [string, string]),
                  ...categoryOptions.map(
                      (option) =>
                          [
                              categoryPrefix + option.value,
                              t('commissions.categoryOption', { name: option.label }),
                          ] as [string, string],
                  ),
              ]
            : vehicleOptions.map((option) => [option.value, option.label] as [string, string]);
    const existing = settings.find(
        (value) => value.scope === scope && (scope === 'GENERAL' || targetOf(value) === target),
    );
    const category = target.startsWith(categoryPrefix) ? target.slice(categoryPrefix.length) : null;
    const duplicate = !item && !!existing;
    async function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (lock.current) return;
        const invalid: Record<string, string> = {};
        if (scope !== 'GENERAL' && !options.some(([value]) => value === target)) invalid.target = 'required';
        const amount = percent.trim().replace(',', '.');
        if (enabled && (!/^\d{1,3}(\.\d{1,2})?$/.test(amount) || Number(amount) > 100))
            invalid.percent = 'commission_percent';
        setErrors(invalid);
        setError(undefined);
        if (duplicate || Object.keys(invalid).length) return;
        lock.current = true;
        setBusy(true);
        try {
            const saved = await request<Setting>('/api/admin/commissions', {
                method: 'PUT',
                body: {
                    scope,
                    serviceType: scope === 'SERVICE' && !category ? target : null,
                    serviceCategory: scope === 'SERVICE' ? category : null,
                    vehicleType: scope === 'VEHICLE' ? target : null,
                    enabled,
                    percent: enabled ? amount : null,
                },
            });
            await onSaved(saved);
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError) setErrors(caught.fieldErrors);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <>
            <form className="sg-form admin-settings-form" onSubmit={submit} noValidate>
                {!item && (
                    <FilterTabs
                        caption
                        label={t('commissions.scope')}
                        value={scope}
                        onChange={(v) => {
                            setScope(v as Scope);
                            setTarget('');
                            setErrors({});
                        }}
                        options={[...scopes.map((v) => [v, t('commissions.scopes.' + v)] as const)]}
                        id="commission-scope"
                        disabled={busy}
                        error={errors.scope}
                    />
                )}
                {!item && scope !== 'GENERAL' && (
                    <FilterTabs
                        caption
                        wrap
                        id="commission-target"
                        label={t(scope === 'SERVICE' ? 'commissions.service' : 'vehicle.fields.type')}
                        value={target}
                        disabled={busy}
                        error={
                            errors.target ||
                            errors.serviceType ||
                            errors.serviceCategory ||
                            errors.vehicleType
                        }
                        onChange={setTarget}
                        options={options}
                    />
                )}
                {duplicate && (
                    <p className="sg-field-error" role="alert">
                        {t('commissions.duplicate')}
                    </p>
                )}
                <label className="sg-check">
                    <input
                        type="checkbox"
                        checked={enabled}
                        disabled={busy}
                        onChange={(event) => setEnabled(event.target.checked)}
                    />
                    <span>{t('commissions.enabled')}</span>
                </label>
                {enabled && (
                    <Field
                        id="commission-percent"
                        name="percent"
                        label="adminWorkspace.rate"
                        error={errors.percent}
                        hint="commissions.percentHint"
                    >
                        <div className="aw-percent">
                            <input
                                id="commission-percent"
                                className="sg-input"
                                inputMode="decimal"
                                aria-label={t('commissions.percent')}
                                required
                                value={percent}
                                disabled={busy}
                                maxLength={6}
                                aria-invalid={!!errors.percent}
                                onChange={(event) => setPercent(event.target.value)}
                            />
                            <span aria-hidden="true">%</span>
                        </div>
                    </Field>
                )}
                <FormError error={error} />
                <button type="submit" className="sg-btn sg-btn--primary" disabled={busy || duplicate}>
                    {t('adminSettings.save')}
                </button>
            </form>
        </>
    );
}
