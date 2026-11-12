import { PublicId } from '../components/PublicId';
import { AdminPromotions } from '../promotions/PromotionPanels';
import { Statistics } from '../admin/Statistics';
import { Commissions } from '../admin/Commissions';
import { AdminBalances } from '../admin/Balances';
import { Catalogs } from '../admin/Catalogs';
import { AdminReviews } from '../admin/Reviews';
import { useEffect } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { Page } from '../types';
import { Field, Guest, Money, State } from '../components/ui';

import type { UserRow, Listing, OrderRow, AdminAction } from '../admin/types';
import { AdminStatus, useAdmin, Results, Pager, ReasonAction } from '../admin/common';
import { UserDetails } from '../admin/UserDetails';
import { OrderDetails } from '../admin/OrderDetails';
import { ComplaintList } from '../complaints/ComplaintList';
import { ActionRows } from '../admin/ActionRows';

const listingTypes = ['TRIP', 'CARGO', 'ANIMALS', 'PARCEL_ORDER', 'RIDE_REQUEST', 'FREE_TRANSPORT'];
const orderTypes = ['PASSENGER', 'PARCEL', 'CARGO', 'ANIMALS', 'PARCEL_ORDER', 'RIDE', 'FREE_TRANSPORT'];
const tabs = [
    'statistics',
    'users',
    'listings',
    'orders',
    'complaints',
    'promotions',
    'commissions',
    'balances',
    'catalog',
    'reviews',
    'actions',
] as const;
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
function AdminContent({ tab }: { tab: (typeof tabs)[number] }) {
    const { t } = useLanguage();
    const [params, setParams] = useSearchParams();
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
            <nav className="feed-modes" aria-label={t('profileUi.admin')}>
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
            {tab === 'statistics' ? (
                <Statistics />
            ) : tab === 'promotions' ? (
                <AdminPromotions />
            ) : tab === 'commissions' ? (
                <Commissions />
            ) : tab === 'balances' ? (
                <AdminBalances />
            ) : tab === 'catalog' ? (
                <Catalogs />
            ) : tab === 'reviews' ? (
                <AdminReviews />
            ) : tab === 'complaints' ? (
                <ComplaintList admin />
            ) : id && (tab === 'users' || tab === 'orders') ? (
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
                        {(tab === 'users' || tab === 'listings' || tab === 'orders') && (
                            <Field
                                id="admin-search"
                                label={
                                    tab === 'orders'
                                        ? 'publicId.search'
                                        : tab === 'listings'
                                          ? 'publicId.listingSearch'
                                          : 'admin.search'
                                }
                            >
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
                                        'CHAT_VIEWED',
                                        'CATALOG_ITEM_CREATED',
                                        'CATALOG_ITEM_UPDATED',
                                        'CATALOG_ITEM_DELETED',
                                        'REVIEW_HIDDEN',
                                        'COMPLAINT_REVIEWED',
                                        'COMPLAINT_CLOSED',
                                        'BALANCE_TOPPED_UP',
                                        'BALANCE_ADJUSTED',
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
                                            <PublicId value={item.publicId} href={item.link} />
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
                                            <PublicId
                                                value={order.publicId}
                                                href={`/admin.html?tab=orders&type=${order.type}&id=${order.id}`}
                                            />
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
    const [params] = useSearchParams();
    const requestedTab = params.get('tab');
    const tab = tabs.find((value) => value === requestedTab) ?? 'users';
    const title = account?.roles.includes('ADMIN') ? t(`admin.tabs.${tab}`) : t('profileUi.admin');
    useEffect(() => {
        document.title = `${title} · SaparGo`;
    }, [title]);
    return (
        <div className="sg-page">
            <div className="sg-container admin-page">
                <h1>{title}</h1>
                {!account ? (
                    <Guest next="/admin.html" />
                ) : !account.roles.includes('ADMIN') ? (
                    <State state="error" title="future.admin.deniedTitle" />
                ) : (
                    <AdminContent tab={tab} />
                )}
            </div>
        </div>
    );
}
