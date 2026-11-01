import { useRef, useState, type FormEvent, type ReactNode } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, query, request } from '../api';
import { useSession } from '../session';
import { useLanguage, hasTranslation } from '../i18n';
import type { Page, Person, Place, Restriction, Vehicle } from '../types';
import { DateTime, Field, FormError, Guest, Modal, Money, State } from '../components/ui';
import { Photos } from '../components/Photos';

interface UserRow extends Person {
    email: string;
    phone: string | null;
    roles: string[];
    createdAt: string;
    vehicle?: Vehicle | null;
}
interface RestrictionRow extends Restriction {
    id: string;
    status: string;
    createdAt: string;
    createdBy: Person;
    liftedAt: string | null;
    liftedBy: Person | null;
    liftReason: string | null;
}
interface Listing {
    id: string;
    type: string;
    status: string;
    author: Person;
    from: string;
    to: string;
    removed: boolean;
    removalReason: string | null;
    authorRestricted: boolean;
    visibleInSearch: boolean;
    link: string;
}
interface OrderRow {
    id: string;
    type: string;
    status: string;
    customer: Person;
    driver: Person;
    from: string;
    to: string;
    price: string | null;
}
interface History {
    entity: string;
    status: string;
    changedAt: string;
    byAdmin: boolean;
    reason: string | null;
}
interface AdminAction {
    id: string;
    admin: Person;
    action: string;
    reason: string;
    createdAt: string;
    targetType: string;
    targetKind: string;
    targetId: string;
    changes: Record<string, unknown>;
}
interface OrderDetail {
    id: string;
    type: string;
    status: string;
    cancellable: boolean;
    link: string;
    participants: (UserRow & { role: string; restrictions: RestrictionRow[] })[];
    history: History[];
    adminActions: AdminAction[];
    conditions: {
        from: Place | null;
        to: Place | null;
        area: Place | null;
        departureAt: string | null;
        date: string | null;
        price: string | null;
        description: string | null;
        comment: string | null;
        vehicle: Vehicle | null;
    };
}
const listingTypes = ['TRIP', 'CARGO', 'ANIMALS', 'PARCEL_ORDER', 'RIDE_REQUEST', 'FREE_TRANSPORT'];
const orderTypes = ['PASSENGER', 'PARCEL', 'CARGO', 'ANIMALS', 'PARCEL_ORDER', 'RIDE', 'FREE_TRANSPORT'];
const tabs = ['users', 'listings', 'orders', 'actions'] as const;
const statuses = [
    'OPEN',
    'PUBLISHED',
    'PENDING',
    'WAITING_PRICE',
    'PRICE_OFFERED',
    'CONFIRMED',
    'DRIVER_SELECTED',
    'ACCEPTED',
    'BOOKED',
    'COMPLETED',
    'CANCELLED',
    'WITHDRAWN',
    'REJECTED',
    'NOT_SELECTED',
    'CLOSED',
];
export function AdminStatus({ value }: { value: string }) {
    const { t } = useLanguage();
    return (
        <span className="sg-chip">
            {t(
                hasTranslation(`moderation.statuses.${value}`)
                    ? `moderation.statuses.${value}`
                    : `status.offer.${value}`,
            )}
        </span>
    );
}
function useAdmin<T>(path: string, params: Record<string, string | number | undefined> = {}) {
    const { account } = useSession();
    return useQuery({
        queryKey: ['admin', account?.id, path, params],
        queryFn: ({ signal }) => request<T>(query(`/api/admin/${path}`, params), { signal }),
    });
}
function Results<T>({
    result,
    children,
}: {
    result: ReturnType<typeof useAdmin<T>>;
    children: (data: T) => ReactNode;
}) {
    return result.isPending ? (
        <State />
    ) : result.isError ? (
        <State state="error" retry={() => void result.refetch()} />
    ) : (
        children(result.data)
    );
}
function Pager({
    page,
    data,
    setPage,
}: {
    page: number;
    data?: Page<unknown>;
    setPage: (page: number) => void;
}) {
    const { t } = useLanguage();
    return data && data.totalElements > data.size ? (
        <div className="integration-row">
            <button className="sg-btn sg-btn--outline" disabled={!page} onClick={() => setPage(page - 1)}>
                {t('common.back')}
            </button>
            <span>
                {page + 1} / {Math.ceil(data.totalElements / data.size)}
            </span>
            <button
                className="sg-btn sg-btn--outline"
                disabled={(page + 1) * data.size >= data.totalElements}
                onClick={() => setPage(page + 1)}
            >
                {t('admin.next')}
            </button>
        </div>
    ) : null;
}
function ReasonAction({
    label,
    path,
    target,
    children,
}: {
    label: string;
    path: string;
    target: string;
    children?: ReactNode;
}) {
    const { t } = useLanguage();
    const client = useQueryClient();
    const [open, setOpen] = useState(false);
    const [reason, setReason] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const lock = useRef(false);
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current || !reason.trim()) return;
        lock.current = true;
        setBusy(true);
        setError(undefined);
        try {
            await request(path, { method: 'POST', body: { reason: reason.trim() } });
            await client.invalidateQueries({ queryKey: ['admin'] });
            setOpen(false);
            setReason('');
        } catch (caught) {
            setError(caught);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <>
            <button
                className="sg-btn sg-btn--outline"
                onClick={() => {
                    setError(undefined);
                    setOpen(true);
                }}
            >
                {t(label)}
            </button>
            {open && (
                <Modal
                    title={label}
                    onClose={() => {
                        if (!busy) setOpen(false);
                    }}
                >
                    <form className="sg-form" onSubmit={submit}>
                        <p>{target}</p>
                        {children}
                        <Field id="admin-reason" label="moderation.reason">
                            <textarea
                                id="admin-reason"
                                className="sg-textarea"
                                required
                                maxLength={1000}
                                value={reason}
                                onChange={(event) => setReason(event.target.value)}
                            />
                        </Field>
                        <FormError error={error} />
                        <button className="sg-btn sg-btn--primary" disabled={busy || !reason.trim()}>
                            {t(label)}
                        </button>
                    </form>
                </Modal>
            )}
        </>
    );
}
function RestrictionForm({ user }: { user: UserRow }) {
    const { t } = useLanguage();
    const client = useQueryClient();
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
function UserDetails({ id }: { id: string }) {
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
                            <Link to={`/admin.html?tab=actions&userId=${user.id}`}>
                                {t('admin.tabs.actions')}
                            </Link>
                        </div>
                        {!user.roles.includes('ADMIN') && <RestrictionForm user={user} />}
                    </section>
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
function StatusHistory({ items }: { items: History[] }) {
    const { t } = useLanguage();
    return (
        <ol className="admin-timeline">
            {items.map((item, index) => (
                <li key={`${item.changedAt}:${index}`}>
                    <AdminStatus value={item.status} /> <DateTime value={item.changedAt} />
                    {item.byAdmin && <strong> · {t('admin.byAdmin')}</strong>}
                    {item.reason && <p>{item.reason}</p>}
                </li>
            ))}
        </ol>
    );
}
function OrderDetails({ type, id }: { type: string; id: string }) {
    const { t } = useLanguage();
    const result = useAdmin<OrderDetail>(`orders/${encodeURIComponent(type)}/${encodeURIComponent(id)}`);
    return (
        <Results result={result}>
            {(order) => (
                <div className="integration-list">
                    <section className="sg-card integration-card">
                        <h2>{t(`admin.kinds.${order.type}`)}</h2>
                        <AdminStatus value={order.status} />
                        <p>
                            {order.conditions.from?.label || order.conditions.area?.label}{' '}
                            {order.conditions.to && `→ ${order.conditions.to.label}`}
                        </p>
                        {(order.conditions.departureAt || order.conditions.date) && (
                            <p>
                                <DateTime value={(order.conditions.departureAt || order.conditions.date)!} />
                            </p>
                        )}
                        <p>
                            <Money value={order.conditions.price} />
                        </p>
                        <p>{order.conditions.description}</p>
                        <p>{order.conditions.comment}</p>
                        <Link to={order.link}>{t('my.open')}</Link>
                    </section>
                    <section className="sg-card integration-card">
                        <h2>{t('admin.participants')}</h2>
                        {order.participants.map((person) => (
                            <div className="admin-history" key={person.id}>
                                <Link to={`/admin.html?tab=users&id=${person.id}`}>{person.name}</Link>
                                <p>
                                    {t(`admin.participantRoles.${person.role}`)} · {person.email} ·{' '}
                                    {person.phone}
                                </p>
                                {person.restrictions.map((entry) => (
                                    <p key={entry.id}>
                                        {t(`moderation.types.${entry.type}`)}: {entry.reason}
                                    </p>
                                ))}
                            </div>
                        ))}
                        {order.cancellable && (
                            <ReasonAction
                                label="admin.cancelOrder"
                                target={`${t(`admin.kinds.${order.type}`)} · ${order.conditions.from?.label || ''} → ${order.conditions.to?.label || ''}`}
                                path={`/api/admin/orders/${order.type}/${order.id}/cancel`}
                            >
                                <p>{t('admin.cancelHint')}</p>
                            </ReasonAction>
                        )}
                    </section>
                    <section className="sg-card integration-card">
                        <h2>{t('admin.orderHistory')}</h2>
                        <StatusHistory items={order.history} />
                    </section>
                    {!!order.adminActions.length && (
                        <section className="sg-card integration-card">
                            <h2>{t('admin.tabs.actions')}</h2>
                            <ActionRows items={order.adminActions} />
                        </section>
                    )}
                </div>
            )}
        </Results>
    );
}
function ActionRows({ items }: { items: AdminAction[] }) {
    const { t } = useLanguage();
    return (
        <>
            {items.map((item) => (
                <article className="admin-history" key={item.id}>
                    <h3>{t(`admin.actions.${item.action}`)}</h3>
                    <p>
                        {item.admin.name} · <DateTime value={item.createdAt} />
                    </p>
                    <p>{item.reason}</p>
                    <p>{t(`admin.kinds.${item.targetKind}`)}</p>
                    <details>
                        <summary>{t('admin.changes')}</summary>
                        <dl>
                            {Object.entries(item.changes).map(([key, value]) => (
                                <div key={key}>
                                    <dt>{t(`admin.changeFields.${key}`)}</dt>
                                    <dd>
                                        {value && typeof value === 'object'
                                            ? Object.entries(value).map(([name, entry]) => (
                                                  <span key={name}>
                                                      {t(`admin.changeFields.${name}`)}:{' '}
                                                      {typeof entry === 'string' &&
                                                      hasTranslation(`moderation.statuses.${entry}`)
                                                          ? t(`moderation.statuses.${entry}`)
                                                          : String(entry)}{' '}
                                                  </span>
                                              ))
                                            : String(value ?? '')}
                                    </dd>
                                </div>
                            ))}
                        </dl>
                    </details>
                </article>
            ))}
        </>
    );
}
function AdminContent() {
    const { t } = useLanguage();
    const [params, setParams] = useSearchParams();
    const tab = tabs.includes(params.get('tab') as (typeof tabs)[number]) ? params.get('tab')! : 'users';
    const id = params.get('id');
    const type = params.get('type') || '';
    const page = Math.max(0, Number(params.get('page')) || 0);
    const filter = Object.fromEntries(
        [...params].filter(([key]) =>
            ['q', 'type', 'status', 'authorId', 'participantId', 'removed', 'userId', 'action'].includes(key),
        ),
    );
    function update(name: string, value: string) {
        const next = new URLSearchParams(params);
        next.delete('id');
        next.delete('page');
        value ? next.set(name, value) : next.delete(name);
        setParams(next);
    }
    function setPage(value: number) {
        const next = new URLSearchParams(params);
        next.set('page', String(value));
        setParams(next);
    }
    return (
        <>
            <nav className="feed-modes" aria-label={t('future.admin.title')}>
                {tabs.map((value) => (
                    <Link
                        key={value}
                        className={`feed-mode${tab === value ? ' is-active' : ''}`}
                        to={`/admin.html?tab=${value}`}
                        aria-current={tab === value ? 'page' : undefined}
                    >
                        {t(`admin.tabs.${value}`)}
                    </Link>
                ))}
            </nav>
            {id && (tab === 'users' || tab === 'orders') ? (
                <>
                    <Link className="sg-inline-action" to={`/admin.html?tab=${tab}`}>
                        {t('common.back')}
                    </Link>
                    {tab === 'users' ? (
                        <UserDetails key={id} id={id} />
                    ) : (
                        <OrderDetails key={`${type}:${id}`} type={type} id={id} />
                    )}
                </>
            ) : (
                <>
                    <form
                        className="sg-card integration-card admin-filters"
                        onSubmit={(event) => {
                            event.preventDefault();
                            const data = new FormData(event.currentTarget);
                            update('q', String(data.get('q') || '').trim());
                        }}
                    >
                        {(tab === 'users' || tab === 'listings') && (
                            <Field id="admin-search" label="admin.search">
                                <input
                                    key={`${tab}:${params.get('q')}`}
                                    id="admin-search"
                                    name="q"
                                    className="sg-input"
                                    maxLength={100}
                                    defaultValue={params.get('q') || ''}
                                />
                                <button className="sg-btn sg-btn--outline">{t('search.submit')}</button>
                            </Field>
                        )}
                        {(tab === 'listings' || tab === 'orders') && (
                            <>
                                <Field id="admin-type" label="admin.kind">
                                    <select
                                        id="admin-type"
                                        className="sg-select"
                                        value={type}
                                        onChange={(event) => update('type', event.target.value)}
                                    >
                                        <option value="">{t('admin.all')}</option>
                                        {(tab === 'listings' ? listingTypes : orderTypes).map((value) => (
                                            <option key={value} value={value}>
                                                {t(`admin.kinds.${value}`)}
                                            </option>
                                        ))}
                                    </select>
                                </Field>
                                <Field id="admin-status" label="admin.status">
                                    <select
                                        id="admin-status"
                                        className="sg-select"
                                        value={params.get('status') || ''}
                                        onChange={(event) => update('status', event.target.value)}
                                    >
                                        <option value="">{t('admin.all')}</option>
                                        {statuses.map((value) => (
                                            <option key={value} value={value}>
                                                {t(`moderation.statuses.${value}`)}
                                            </option>
                                        ))}
                                    </select>
                                </Field>
                            </>
                        )}
                        {tab === 'listings' && (
                            <Field id="admin-removed" label="admin.visibility">
                                <select
                                    id="admin-removed"
                                    className="sg-select"
                                    value={params.get('removed') || ''}
                                    onChange={(event) => update('removed', event.target.value)}
                                >
                                    <option value="">{t('admin.all')}</option>
                                    <option value="false">{t('admin.notRemoved')}</option>
                                    <option value="true">{t('admin.removed')}</option>
                                </select>
                            </Field>
                        )}
                        {tab === 'actions' && (
                            <Field id="admin-action" label="admin.action">
                                <select
                                    id="admin-action"
                                    className="sg-select"
                                    value={params.get('action') || ''}
                                    onChange={(event) => update('action', event.target.value)}
                                >
                                    <option value="">{t('admin.all')}</option>
                                    {[
                                        'RESTRICTION_APPLIED',
                                        'RESTRICTION_LIFTED',
                                        'LISTING_REMOVED',
                                        'ORDER_CANCELLED',
                                    ].map((value) => (
                                        <option key={value} value={value}>
                                            {t(`admin.actions.${value}`)}
                                        </option>
                                    ))}
                                </select>
                            </Field>
                        )}
                        <Link to={`/admin.html?tab=${tab}`}>{t('search.reset')}</Link>
                    </form>
                    <AdminList tab={tab} filter={filter} page={page} setPage={setPage} />
                </>
            )}
        </>
    );
}
function AdminList({
    tab,
    filter,
    page,
    setPage,
}: {
    tab: string;
    filter: Record<string, string>;
    page: number;
    setPage: (page: number) => void;
}) {
    const { t } = useLanguage();
    const result = useAdmin<Page<UserRow | Listing | OrderRow | AdminAction>>(tab, {
        ...filter,
        page,
        size: 20,
    });
    return (
        <>
            <Results result={result}>
                {(data) =>
                    !data.items.length ? (
                        <State state="empty" />
                    ) : (
                        <div className="integration-list">
                            {data.items.map((value) => {
                                if (tab === 'users') {
                                    const user = value as UserRow;
                                    return (
                                        <article className="sg-card integration-card" key={user.id}>
                                            <Link to={`/admin.html?tab=users&id=${user.id}`}>
                                                <h2>{user.name}</h2>
                                            </Link>
                                            <p>
                                                {user.email} · {user.phone || t('admin.noPhone')}
                                            </p>
                                            <p>
                                                {user.roles
                                                    .map((role) => t(`admin.roles.${role}`))
                                                    .join(', ')}
                                            </p>
                                        </article>
                                    );
                                }
                                if (tab === 'listings') {
                                    const item = value as Listing;
                                    return (
                                        <article
                                            className="sg-card integration-card"
                                            key={`${item.type}:${item.id}`}
                                        >
                                            <h2>{t(`admin.kinds.${item.type}`)}</h2>
                                            <p>
                                                {item.from} → {item.to}
                                            </p>
                                            <AdminStatus value={item.status} />
                                            <p>
                                                <Link to={`/admin.html?tab=users&id=${item.author.id}`}>
                                                    {item.author.name}
                                                </Link>
                                            </p>
                                            <p>
                                                {t(
                                                    item.removed
                                                        ? 'admin.removed'
                                                        : item.visibleInSearch
                                                          ? 'admin.visible'
                                                          : 'admin.hidden',
                                                )}
                                            </p>
                                            {item.removalReason && <p>{item.removalReason}</p>}
                                            <div className="integration-row">
                                                <Link to={item.link}>{t('my.open')}</Link>
                                                {!item.removed && (
                                                    <ReasonAction
                                                        label="admin.removeListing"
                                                        target={`${item.author.name}: ${item.from} → ${item.to}`}
                                                        path={`/api/admin/listings/${item.type}/${item.id}/remove`}
                                                    />
                                                )}
                                            </div>
                                        </article>
                                    );
                                }
                                if (tab === 'orders') {
                                    const order = value as OrderRow;
                                    return (
                                        <article
                                            className="sg-card integration-card"
                                            key={`${order.type}:${order.id}`}
                                        >
                                            <Link
                                                to={`/admin.html?tab=orders&type=${order.type}&id=${order.id}`}
                                            >
                                                <h2>{t(`admin.kinds.${order.type}`)}</h2>
                                            </Link>
                                            <p>
                                                {order.from} → {order.to}
                                            </p>
                                            <AdminStatus value={order.status} />
                                            <p>
                                                {order.customer.name} · {order.driver.name}
                                            </p>
                                            <Money value={order.price} />
                                        </article>
                                    );
                                }
                                return (
                                    <section className="sg-card integration-card" key={value.id}>
                                        <ActionRows items={[value as AdminAction]} />
                                    </section>
                                );
                            })}
                        </div>
                    )
                }
            </Results>
            <Pager page={page} data={result.data} setPage={setPage} />
        </>
    );
}
export default function AdminPage() {
    const { account } = useSession();
    const { t } = useLanguage();
    return (
        <div className="sg-page">
            <div className="sg-container admin-page">
                <h1>{t('future.admin.title')}</h1>
                {!account ? (
                    <Guest next="/admin.html" />
                ) : !account.roles.includes('ADMIN') ? (
                    <State state="error" title="future.admin.deniedTitle" />
                ) : (
                    <AdminContent />
                )}
            </div>
        </div>
    );
}
