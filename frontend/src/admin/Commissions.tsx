import { useRef, useState, type FormEvent } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { Action, DateTime, Field, FormError, Modal } from '../components/ui';
import { Results, useAdmin, useAdminNotice } from './common';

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
    const [editing, setEditing] = useState<Setting | 'new' | null>(null);
    const notice = useAdminNotice();
    async function refresh() {
        await client.invalidateQueries({ queryKey: ['admin'] });
        notice();
    }
    return (
        <section className="admin-settings">
            <p className="sg-hint">{t('commissions.priority')}</p>
            <p className="sg-hint">{t('commissions.statesHint')}</p>
            <Results result={result}>
                {(settings) => (
                    <>
                        <button className="sg-btn sg-btn--primary" onClick={() => setEditing('new')}>
                            {t('commissions.add')}
                        </button>
                        {scopes.map((scope) => (
                            <section key={scope} className="admin-settings-group">
                                <h2>{t(`commissions.scopes.${scope}`)}</h2>
                                {!settings.some((item) => item.scope === scope) && (
                                    <p className="sg-muted">{t('commissions.notSet')}</p>
                                )}
                                {settings
                                    .filter((item) => item.scope === scope)
                                    .map((item) => (
                                        <article className="sg-card integration-card" key={item.id}>
                                            <h3>
                                                {t(
                                                    item.vehicleType
                                                        ? `vehicleType.${item.vehicleType}`
                                                        : item.serviceType
                                                          ? `admin.kinds.${item.serviceType}`
                                                          : 'commissions.scopes.GENERAL',
                                                )}
                                            </h3>
                                            <p className="admin-setting-value">
                                                {item.enabled
                                                    ? `${item.percent}%`
                                                    : t('commissions.disabled')}
                                            </p>
                                            <p className="sg-muted">
                                                {t('adminSettings.updated')}{' '}
                                                <DateTime value={item.updatedAt} />
                                            </p>
                                            <div className="integration-row">
                                                <button
                                                    className="sg-btn sg-btn--outline"
                                                    onClick={() => setEditing(item)}
                                                >
                                                    {t('adminSettings.edit')}
                                                </button>
                                                <Action
                                                    label="adminSettings.delete"
                                                    confirm="commissions.deleteTitle"
                                                    confirmDetails={<p>{t('commissions.deleteHint')}</p>}
                                                    action={async () => {
                                                        await request(`/api/admin/commissions/${item.id}`, {
                                                            method: 'DELETE',
                                                        });
                                                        await refresh();
                                                    }}
                                                />
                                            </div>
                                        </article>
                                    ))}
                            </section>
                        ))}
                        {editing && (
                            <CommissionEditor
                                key={editing === 'new' ? 'new' : editing.id}
                                item={editing === 'new' ? undefined : editing}
                                settings={settings}
                                onClose={() => setEditing(null)}
                                onSaved={refresh}
                            />
                        )}
                    </>
                )}
            </Results>
        </section>
    );
}

function CommissionEditor({
    item,
    settings,
    onClose,
    onSaved,
}: {
    item?: Setting;
    settings: Setting[];
    onClose: () => void;
    onSaved: () => Promise<void>;
}) {
    const { t } = useLanguage();
    const [scope, setScope] = useState<Scope>(item?.scope ?? 'GENERAL');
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
            await request('/api/admin/commissions', {
                method: 'PUT',
                body: {
                    scope,
                    serviceType: scope === 'SERVICE' ? target : null,
                    vehicleType: scope === 'VEHICLE' ? target : null,
                    enabled,
                    percent: enabled ? amount : null,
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
        <Modal title={item ? 'commissions.edit' : 'commissions.add'} dismissible={!busy} onClose={onClose}>
            <form className="sg-form admin-settings-form" onSubmit={submit} noValidate>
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
                {scope !== 'GENERAL' && (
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
        </Modal>
    );
}
