import { useRef, useState, type FormEvent } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { useLocation, useNavigate } from 'react-router';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { Action, DateTime, Field, FormError, State } from '../components/ui';
import { Results, useAdmin, useAdminNotice, useListParams } from './common';

import { FilterTabs, RecordWorkspace } from './Workspace';
const scopes = ['GENERAL', 'SERVICE', 'VEHICLE'] as const;
const services = ['PASSENGER', 'PARCEL', 'CARGO', 'ANIMALS', 'PARCEL_ORDER', 'RIDE', 'FREE_TRANSPORT'];
const vehicles = ['CAR', 'MINIVAN', 'PORTER', 'GAZELLE', 'TRUCK'];
type Scope = (typeof scopes)[number];
interface Setting {
    id: string;
    scope: Scope;
    serviceType: string | null;
    vehicleType: string | null;
    enabled: boolean;
    percent: number | null;
    updatedAt: string;
}

export function Commissions() {
    const { t } = useLanguage();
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
        return t(
            item.vehicleType
                ? 'vehicleType.' + item.vehicleType
                : item.serviceType
                  ? 'admin.kinds.' + item.serviceType
                  : 'commissions.scopes.GENERAL',
        );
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
                        <h2>{item ? title(item) : t('commissions.add')}</h2>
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
                                navigate(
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
    const [target, setTarget] = useState(item?.serviceType ?? item?.vehicleType ?? '');
    const [enabled, setEnabled] = useState(item?.enabled ?? true);
    const [percent, setPercent] = useState(String(item?.percent ?? ''));
    const [error, setError] = useState<unknown>();
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    const options = scope === 'SERVICE' ? services : vehicles;
    const existing = settings.find(
        (value) =>
            value.scope === scope &&
            (scope === 'GENERAL' || (value.serviceType ?? value.vehicleType) === target),
    );
    const duplicate = !item && !!existing;
    async function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (lock.current) return;
        const invalid: Record<string, string> = {};
        if (scope !== 'GENERAL' && !options.includes(target)) invalid.target = 'required';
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
                    serviceType: scope === 'SERVICE' ? target : null,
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
                    <Field id="commission-scope" label="commissions.scope" error={errors.scope}>
                        <select
                            id="commission-scope"
                            className="sg-select"
                            value={scope}
                            disabled={!!item || busy}
                            onChange={(event) => {
                                setScope(event.target.value as Scope);
                                setTarget('');
                                setErrors({});
                            }}
                        >
                            {scopes.map((value) => (
                                <option key={value} value={value}>
                                    {t(`commissions.scopes.${value}`)}
                                </option>
                            ))}
                        </select>
                    </Field>
                )}
                {!item && scope !== 'GENERAL' && (
                    <Field
                        id="commission-target"
                        label={scope === 'SERVICE' ? 'commissions.service' : 'vehicle.fields.type'}
                        error={errors.target || errors.serviceType || errors.vehicleType}
                    >
                        <select
                            id="commission-target"
                            className="sg-select"
                            required
                            value={target}
                            disabled={!!item || busy}
                            onChange={(event) => setTarget(event.target.value)}
                        >
                            <option value="">{t('common.choose')}</option>
                            {options.map((value) => (
                                <option key={value} value={value}>
                                    {t(`${scope === 'SERVICE' ? 'admin.kinds' : 'vehicleType'}.${value}`)}
                                </option>
                            ))}
                        </select>
                    </Field>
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
                        label="commissions.percent"
                        error={errors.percent}
                        hint="commissions.percentHint"
                    >
                        <input
                            id="commission-percent"
                            className="sg-input"
                            inputMode="decimal"
                            required
                            value={percent}
                            disabled={busy}
                            maxLength={6}
                            aria-invalid={!!errors.percent}
                            onChange={(event) => setPercent(event.target.value)}
                        />
                    </Field>
                )}
                <FormError error={error} />
                <button className="sg-btn sg-btn--primary" disabled={busy || duplicate}>
                    {t('adminSettings.save')}
                </button>
            </form>
        </>
    );
}
