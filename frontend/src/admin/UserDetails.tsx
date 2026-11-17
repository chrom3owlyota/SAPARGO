import { RecordHeading } from './RecordHeading';
import { useRef, useState, type FormEvent } from 'react';
import { AdminLink as Link, FilterTabs } from './Workspace';
import { useQueryClient } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { DateTime, Field, FormError } from '../components/ui';
import { Photos } from '../components/Photos';
import { nextExpiry } from '../promotions/api';

import type { UserRow, RestrictionRow } from './types';
import { AdminStatus, useAdmin, useAdminNotice, Results, ReasonAction } from './common';
import { UserCancellations } from './CancellationReviews';

function RestrictionForm({ user, active }: { user: UserRow; active: RestrictionRow[] }) {
    const { t } = useLanguage();
    const client = useQueryClient();
    const notice = useAdminNotice();
    const [type, setType] = useState('ACTIONS');
    const [permanent, setPermanent] = useState(false);
    const [until, setUntil] = useState('');
    const [reason, setReason] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const lock = useRef(false);
    const duplicate = active.some((entry) => entry.type === type);
    const expired = Boolean(until) && !(Date.parse(until + ':00+06:00') > Date.now());
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current || duplicate) return;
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
            setUntil('');
            setPermanent(false);
            setType('ACTIONS');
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
        <section className="aw-block aw-restriction">
            <h3>{t('moderation.restrict')}</h3>
            {active.map((entry) => (
                <div key={entry.id} className="aw-active-restriction">
                    <strong>{t('moderation.types.' + entry.type)}</strong>
                    <span>
                        {entry.endsAt ? <DateTime value={entry.endsAt} /> : t('moderation.permanent')}
                    </span>
                    <p>{entry.reason}</p>
                </div>
            ))}
            <form className="sg-form" onSubmit={submit}>
                <FilterTabs
                    caption
                    label={t('moderation.type')}
                    value={type}
                    onChange={setType}
                    options={[...['ACTIONS', 'LOGIN'].map((v) => [v, t('moderation.types.' + v)] as const)]}
                    disabled={busy}
                />
                <p className="sg-hint">{t(`moderation.hints.${type}`)}</p>
                <FilterTabs
                    caption
                    label={t('adminWorkspace.term')}
                    value={permanent ? 'permanent' : 'until'}
                    onChange={(v) => setPermanent(v === 'permanent')}
                    disabled={busy}
                    options={[
                        ['until', t('adminWorkspace.untilDate')],
                        ['permanent', t('moderation.permanent')],
                    ]}
                />
                {!permanent && (
                    <Field id="restriction-until" label="moderation.until">
                        <input
                            id="restriction-until"
                            className="sg-input"
                            type="datetime-local"
                            required
                            disabled={busy}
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
                        disabled={busy}
                        maxLength={1000}
                        value={reason}
                        onChange={(event) => setReason(event.target.value)}
                    />
                </Field>
                {duplicate && (
                    <p role="status" className="sg-hint">
                        {t('errors.restriction_already_active')}
                    </p>
                )}
                {!permanent && expired && (
                    <p className="sg-field-error" role="alert">
                        {t('fieldErrors.must_be_future')}
                    </p>
                )}
                <FormError error={error} />
                <button
                    type="submit"
                    className="sg-btn sg-btn--primary"
                    disabled={busy || duplicate || !reason.trim() || (!permanent && (!until || expired))}
                >
                    {t(type === 'LOGIN' ? 'adminWorkspace.blockLogin' : 'adminWorkspace.restrictActions')}
                </button>
            </form>
        </section>
    );
}
export function UserDetails({ id }: { id: string }) {
    const { t } = useLanguage();
    const result = useAdmin<UserRow>(`users/${encodeURIComponent(id)}`);
    const restrictions = useAdmin<{ active: RestrictionRow[]; history: RestrictionRow[] }>(
        `users/${encodeURIComponent(id)}/restrictions`,
        {},
        ({ active }) => {
            const delay = nextExpiry(active.flatMap((entry) => (entry.endsAt ? [entry.endsAt] : [])));
            return delay && Math.min(delay, 24 * 60 * 60 * 1000);
        },
    );
    return (
        <Results result={result}>
            {(user) => (
                <div className="integration-list">
                    <section className="sg-card integration-card">
                        <RecordHeading
                            kind="users"
                            icon="user"
                            reference={'ID ' + user.id}
                            title={user.name}
                            status={user.roles.map((role) => t('admin.roles.' + role)).join(' · ')}
                        />
                        <p>
                            {user.email} · {user.phone || t('admin.noPhone')}
                        </p>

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
                        {!user.roles.includes('ADMIN') && (
                            <Results result={restrictions}>
                                {(data) => <RestrictionForm key={user.id} user={user} active={data.active} />}
                            </Results>
                        )}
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
