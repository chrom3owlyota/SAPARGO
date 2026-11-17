import { useRef, useState, type FormEvent } from 'react';
import { AdminLink as Link } from './Workspace';
import { useQueryClient } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { DateTime, Field, FormError, Modal } from '../components/ui';
import { Photos } from '../components/Photos';

import type { UserRow, RestrictionRow } from './types';
import { AdminStatus, useAdmin, useAdminNotice, Results, ReasonAction } from './common';
import { UserCancellations } from './CancellationReviews';

function RestrictionForm({ user }: { user: UserRow }) {
    const { t } = useLanguage();
    const client = useQueryClient();
    const notice = useAdminNotice();
    const [open, setOpen] = useState(false);
    const [type, setType] = useState('ACTIONS');
    const [permanent, setPermanent] = useState(false);
    const [until, setUntil] = useState('');
    const [reason, setReason] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const lock = useRef(false);
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current) return;
        setError(undefined);
        const endsAt = permanent ? null : `${until}:00+06:00`;
        if (
            !reason.trim() ||
            (!permanent &&
                (!until || !Number.isFinite(Date.parse(endsAt!)) || Date.parse(endsAt!) <= Date.now()))
        ) {
            setError(new ApiError(400, 'validation_failed'));
            return;
        }
        lock.current = true;
        setBusy(true);
        try {
            await request(`/api/admin/users/${user.id}/restrictions`, {
                method: 'POST',
                body: { type, reason: reason.trim(), permanent, endsAt },
            });
            await client.invalidateQueries({ queryKey: ['admin'] });
            setOpen(false);
            setReason('');
            notice();
        } catch (caught) {
            setError(caught);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <>
            <button className="sg-btn sg-btn--primary" onClick={() => setOpen(true)}>
                {t('moderation.restrict')}
            </button>
            {open && (
                <Modal
                    title="moderation.restrict"
                    onClose={() => {
                        if (!busy) setOpen(false);
                    }}
                >
                    <form className="sg-form" onSubmit={submit}>
                        <p>
                            {user.name} · {user.email}
                        </p>
                        <Field id="restriction-type" label="moderation.type">
                            <select
                                id="restriction-type"
                                className="sg-select"
                                value={type}
                                onChange={(event) => setType(event.target.value)}
                            >
                                {['ACTIONS', 'LOGIN'].map((value) => (
                                    <option key={value} value={value}>
                                        {t(`moderation.types.${value}`)}
                                    </option>
                                ))}
                            </select>
                        </Field>
                        <p className="sg-hint">{t(`moderation.hints.${type}`)}</p>
                        <label className="sg-check">
                            <input
                                type="checkbox"
                                checked={permanent}
                                onChange={(event) => setPermanent(event.target.checked)}
                            />
                            <span>{t('moderation.permanent')}</span>
                        </label>
                        {!permanent && (
                            <Field id="restriction-until" label="moderation.until">
                                <input
                                    id="restriction-until"
                                    className="sg-input"
                                    type="datetime-local"
                                    required
                                    value={until}
                                    onChange={(event) => setUntil(event.target.value)}
                                />
                            </Field>
                        )}
                        <Field id="restriction-reason" label="moderation.reason">
                            <textarea
                                id="restriction-reason"
                                className="sg-textarea"
                                required
                                maxLength={1000}
                                value={reason}
                                onChange={(event) => setReason(event.target.value)}
                            />
                        </Field>
                        <FormError error={error} />
                        <button className="sg-btn sg-btn--primary" disabled={busy}>
                            {t('moderation.restrict')}
                        </button>
                    </form>
                </Modal>
            )}
        </>
    );
}
export function UserDetails({ id }: { id: string }) {
    const { t } = useLanguage();
    const result = useAdmin<UserRow>(`users/${encodeURIComponent(id)}`);
    const restrictions = useAdmin<{ active: RestrictionRow[]; history: RestrictionRow[] }>(
        `users/${encodeURIComponent(id)}/restrictions`,
    );
    return (
        <Results result={result}>
            {(user) => (
                <div className="integration-list">
                    <section className="sg-card integration-card">
                        <h2>{user.name}</h2>
                        <small className="aw-id">ID {user.id}</small>
                        <p>
                            {user.email} · {user.phone || t('admin.noPhone')}
                        </p>
                        <p>{user.roles.map((role) => t(`admin.roles.${role}`)).join(', ')}</p>
                        <p>
                            <DateTime value={user.createdAt} numeric />
                        </p>
                        <Photos ownerType="PROFILE" ownerId={user.id} />
                        {user.vehicle && (
                            <>
                                <h3>{t('freeTransport.vehicle')}</h3>
                                <p>
                                    {user.vehicle.brand} {user.vehicle.model} · {user.vehicle.licensePlate}
                                </p>
                                <p>
                                    {t('vehicle.supportsAnimals')}:{' '}
                                    {t(user.vehicle.supportsAnimalTransport ? 'common.yes' : 'common.no')}
                                </p>
                                <Photos ownerType="VEHICLE" ownerId={user.vehicle.id} />
                            </>
                        )}
                        <div className="integration-row">
                            <Link to={`/admin.html?tab=listings&authorId=${user.id}`}>
                                {t('admin.tabs.listings')}
                            </Link>
                            <Link to={`/admin.html?tab=orders&participantId=${user.id}`}>
                                {t('admin.tabs.orders')}
                            </Link>
                            {user.roles.includes('DRIVER') && (
                                <Link to={`/admin.html?tab=balances&id=${user.id}`}>
                                    {t('balance.current')}
                                </Link>
                            )}
                            <Link to={`/admin.html?tab=actions&userId=${user.id}`}>
                                {t('admin.tabs.actions')}
                            </Link>
                        </div>
                        {!user.roles.includes('ADMIN') && <RestrictionForm user={user} />}
                    </section>
                    <UserCancellations id={user.id} />
                    <section className="sg-card integration-card">
                        <h2>{t('moderation.history')}</h2>
                        <Results result={restrictions}>
                            {(data) =>
                                !data.history.length ? (
                                    <p>{t('moderation.none')}</p>
                                ) : (
                                    data.history.map((entry) => (
                                        <article className="admin-history" key={entry.id}>
                                            <div className="integration-row">
                                                <strong>{t(`moderation.types.${entry.type}`)}</strong>
                                                <AdminStatus value={entry.status} />
                                            </div>
                                            <p>{entry.reason}</p>
                                            <p>
                                                {entry.createdBy.name} · <DateTime value={entry.createdAt} />
                                            </p>
                                            <p>
                                                {entry.endsAt ? (
                                                    <DateTime value={entry.endsAt} />
                                                ) : (
                                                    t('moderation.permanent')
                                                )}
                                            </p>
                                            {entry.liftReason && (
                                                <p>
                                                    {entry.liftedBy?.name}: {entry.liftReason}
                                                </p>
                                            )}
                                            {entry.status === 'ACTIVE' && (
                                                <ReasonAction
                                                    label="moderation.lift"
                                                    target={user.name}
                                                    path={`/api/admin/restrictions/${entry.id}/lift`}
                                                />
                                            )}
                                        </article>
                                    ))
                                )
                            }
                        </Results>
                    </section>
                </div>
            )}
        </Results>
    );
}
