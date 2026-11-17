import { PublicId } from '../components/PublicId';
import { AdminPromotions } from '../promotions/PromotionPanels';
import { Statistics } from '../admin/Statistics';
import { Commissions } from '../admin/Commissions';
import { AdminBalances } from '../admin/Balances';
import { Catalogs } from '../admin/Catalogs';
import { AdminReviews } from '../admin/Reviews';
import { CancellationReviews } from '../admin/CancellationReviews';
import { useEffect } from 'react';
import { Link, useSearchParams } from 'react-router';
import {
    AdminNavigation,
    AdminLink,
    AdminSearch,
    RecordWorkspace,
    FilterTabs,
    adminTabs,
    type AdminTab,
} from '../admin/Workspace';
import '../admin/workspace.css';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { Page } from '../types';
import { DateTime, Field, Guest, State } from '../components/ui';

import type { UserRow, Listing, OrderRow, AdminAction } from '../admin/types';
import {
    AdminNoticeProvider,
    AdminStatus,
    ListEmpty,
    Pager,
    ReasonAction,
    Results,
    useAdmin,
    useListParams,
} from '../admin/common';
import { UserDetails } from '../admin/UserDetails';
import { OrderDetails } from '../admin/OrderDetails';
import { AdminComplaints } from '../admin/Complaints';
import { ActionRows } from '../admin/ActionRows';

const listingTypes = ['TRIP', 'CARGO', 'ANIMALS', 'PARCEL_ORDER', 'RIDE_REQUEST', 'FREE_TRANSPORT'];
const orderTypes = ['PASSENGER', 'PARCEL', 'CARGO', 'ANIMALS', 'PARCEL_ORDER', 'RIDE', 'FREE_TRANSPORT'];
const listingStatuses = [
    'OPEN',
    'PUBLISHED',
    'DRIVER_SELECTED',
    'BOOKED',
    'COMPLETED',
    'CANCELLED',
    'WITHDRAWN',
];
const orderStatuses = [
    'PENDING',
    'WAITING_PRICE',
    'PRICE_OFFERED',
    'CONFIRMED',
    'DRIVER_SELECTED',
    'ACCEPTED',
    'COMPLETED',
    'CANCELLED',
    'REJECTED',
    'CLOSED',
];
const quickOrderStatuses = ['CONFIRMED', 'COMPLETED', 'WAITING_PRICE', 'CANCELLED'];
const actionTypes = [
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
];
const filterKeys = [
    'q',
    'role',
    'type',
    'status',
    'authorId',
    'participantId',
    'removed',
    'userId',
    'action',
];
type RecordTab = 'users' | 'listings' | 'orders' | 'actions';
function AdminContent({ tab }: { tab: AdminTab }) {
    switch (tab) {
        case 'statistics':
            return <Statistics />;
        case 'promotions':
            return <AdminPromotions />;
        case 'commissions':
            return <Commissions />;
        case 'balances':
            return <AdminBalances />;
        case 'catalog':
            return <Catalogs />;
        case 'reviews':
            return <AdminReviews />;
        case 'complaints':
            return <AdminComplaints />;
        case 'cancellations':
            return <CancellationReviews />;
        default:
            return <AdminRecords key={tab} tab={tab} />;
    }
}
function AdminRecords({ tab }: { tab: RecordTab }) {
    const { t } = useLanguage();
    const { params, page, size, setPage, setSize, update } = useListParams('', ['id', 'detailType']);
    const filter = Object.fromEntries([...params].filter(([key]) => filterKeys.includes(key)));
    const result = useAdmin<Page<UserRow | Listing | OrderRow | AdminAction>>(tab, { ...filter, page, size });
    const filters = (
        <>
            {tab !== 'actions' && (
                <AdminSearch
                    label={t(
                        tab === 'orders'
                            ? 'publicId.search'
                            : tab === 'listings'
                              ? 'publicId.listingSearch'
                              : 'adminWorkspace.userSearch',
                    )}
                    value={filter.q || ''}
                    onSubmit={(value) => update('q', value)}
                />
            )}
            {tab === 'users' && (
                <FilterTabs
                    label={t('admin.tabs.users')}
                    value={filter.role || ''}
                    onChange={(v) => update('role', v)}
                    options={[
                        ['', t('admin.all')],
                        ['DRIVER', t('adminWorkspace.drivers')],
                        ['CLIENT', t('adminWorkspace.clients')],
                    ]}
                />
            )}
            {(tab === 'orders' || tab === 'listings') && (
                <>
                    <FilterTabs
                        label={t('admin.status')}
                        value={filter.status || ''}
                        onChange={(value) => update('status', value)}
                        options={[
                            ['', t('admin.all')],
                            ...(tab === 'orders' ? quickOrderStatuses : listingStatuses).map(
                                (value) =>
                                    [
                                        value,
                                        t(
                                            value === 'WAITING_PRICE'
                                                ? 'adminWorkspace.waiting'
                                                : 'moderation.statuses.' + value,
                                        ),
                                    ] as const,
                            ),
                        ]}
                    />
                    <details
                        className="aw-more"
                        open={
                            filter.type ||
                            filter.removed ||
                            (tab === 'orders' && filter.status && !quickOrderStatuses.includes(filter.status))
                                ? true
                                : undefined
                        }
                    >
                        <summary>{t('adminWorkspace.filters')}</summary>
                        {tab === 'orders' && (
                            <Field id="admin-order-status" label="admin.status">
                                <select
                                    id="admin-order-status"
                                    className="sg-select"
                                    value={filter.status || ''}
                                    onChange={(e) => update('status', e.target.value)}
                                >
                                    <option value="">{t('admin.all')}</option>
                                    {orderStatuses.map((status) => (
                                        <option key={status} value={status}>
                                            {t('moderation.statuses.' + status)}
                                        </option>
                                    ))}
                                </select>
                            </Field>
                        )}
                        <Field id="admin-kind" label="admin.kind">
                            <select
                                className="sg-select"
                                id="admin-kind"
                                value={filter.type || ''}
                                onChange={(e) => update('type', e.target.value)}
                            >
                                <option value="">{t('admin.all')}</option>
                                {(tab === 'orders' ? orderTypes : listingTypes).map((x) => (
                                    <option key={x} value={x}>
                                        {t('admin.kinds.' + x)}
                                    </option>
                                ))}
                            </select>
                        </Field>
                        {tab === 'listings' && (
                            <Field id="admin-removed" label="admin.visibility">
                                <select
                                    className="sg-select"
                                    id="admin-removed"
                                    value={filter.removed || ''}
                                    onChange={(e) => update('removed', e.target.value)}
                                >
                                    <option value="">{t('admin.all')}</option>
                                    <option value="false">{t('admin.notRemoved')}</option>
                                    <option value="true">{t('admin.removed')}</option>
                                </select>
                            </Field>
                        )}
                    </details>
                </>
            )}
            {tab === 'actions' && (
                <Field id="admin-action" label="admin.action">
                    <select
                        className="sg-select"
                        id="admin-action"
                        value={filter.action || ''}
                        onChange={(e) => update('action', e.target.value)}
                    >
                        <option value="">{t('admin.all')}</option>
                        {actionTypes.map((x) => (
                            <option key={x} value={x}>
                                {t('admin.actions.' + x)}
                            </option>
                        ))}
                    </select>
                </Field>
            )}
            {(filter.participantId || filter.authorId || filter.userId) && (
                <ParticipantFilter
                    id={filter.participantId || filter.authorId || filter.userId}
                    remove={() =>
                        update(
                            filter.participantId ? 'participantId' : filter.authorId ? 'authorId' : 'userId',
                            '',
                        )
                    }
                />
            )}
            {Object.keys(filter).length > 0 && (
                <Link className="aw-reset" to={'/admin.html?tab=' + tab}>
                    {t('admin.resetFilters')}
                </Link>
            )}
        </>
    );
    return (
        <RecordWorkspace
            tab={tab}
            items={result.data?.items}
            filters={filters}
            listState={
                <Results result={result}>
                    {(data) => (
                        <ListEmpty
                            data={data}
                            filtered={Object.keys(filter).length > 0}
                            onFirstPage={() => setPage(0)}
                        />
                    )}
                </Results>
            }
            footer={<Pager page={page} data={result.data} setPage={setPage} setSize={setSize} />}
            row={(item) => {
                if ('roles' in item)
                    return {
                        id: item.id,
                        title: item.name,
                        meta: item.email,
                        value: item.roles.map((v) => t('admin.roles.' + v)).join(', '),
                        icon: 'user',
                    };
                if ('from' in item)
                    return {
                        id: item.id,
                        kind: item.type,
                        title: item.from + ' → ' + item.to,
                        meta: [item.publicId && '#' + item.publicId, t('admin.kinds.' + item.type)]
                            .filter(Boolean)
                            .join(' · '),
                        value: <AdminStatus value={item.status} />,
                        icon: tab === 'orders' ? 'inbox' : 'megaphone',
                    };
                return {
                    id: item.id,
                    title: t('admin.actions.' + item.action),
                    meta: item.admin.name,
                    value: <DateTime value={item.createdAt} />,
                    icon: 'history',
                };
            }}
            detail={(id, item, kind) => {
                if (tab === 'users') return <UserDetails id={id} />;
                if (tab === 'orders' && kind) return <OrderDetails type={kind} id={id} />;
                if (item && 'author' in item) return <ListingDetails item={item} />;
                if (item && 'action' in item) return <ActionRows items={[item]} />;
                return <p>{t('adminWorkspace.absent')}</p>;
            }}
        />
    );
}
function ParticipantFilter({ id, remove }: { id: string; remove: () => void }) {
    const { t } = useLanguage();
    const result = useAdmin<UserRow>('users/' + encodeURIComponent(id));
    return (
        <button
            type="button"
            className="sg-btn sg-btn--outline aw-person-filter"
            onClick={remove}
            aria-label={t('adminWorkspace.clearParticipant')}
        >
            {result.data?.name || id} ×
        </button>
    );
}
function ListingDetails({ item }: { item: Listing }) {
    const { t } = useLanguage();
    return (
        <article className="sg-card integration-card">
            <small>{t('admin.kinds.' + item.type)}</small>
            <h2>
                {item.from} → {item.to}
            </h2>
            <PublicId value={item.publicId} href={item.link} />
            <AdminStatus value={item.status} />
            <AdminLink to={'/admin.html?tab=users&id=' + item.author.id}>{item.author.name}</AdminLink>
            <p>
                {t(item.removed ? 'admin.removed' : item.visibleInSearch ? 'admin.visible' : 'admin.hidden')}
            </p>
            {item.removalReason && <p>{item.removalReason}</p>}
            <Link to={item.link}>{t('my.open')}</Link>
            {!item.removed && (
                <ReasonAction
                    label="admin.removeListing"
                    target={item.author.name + ' · ' + item.from + ' → ' + item.to}
                    path={'/api/admin/listings/' + item.type + '/' + item.id + '/remove'}
                />
            )}
        </article>
    );
}
export default function AdminPage() {
    const { account } = useSession();
    const { t } = useLanguage();
    const [params] = useSearchParams();
    const requestedTab = params.get('tab');
    const tab = adminTabs.find((value) => value === requestedTab) ?? 'users';
    const title = account?.roles.includes('ADMIN') ? t(`admin.tabs.${tab}`) : t('profileUi.admin');
    useEffect(() => {
        document.title = `${title} · SaparGo`;
    }, [title]);
    return (
        <div className="sg-page">
            <div className="sg-container admin-page admin-workspace">
                {!account ? (
                    <Guest next="/admin.html" />
                ) : !account.roles.includes('ADMIN') ? (
                    <State state="error" title="future.admin.deniedTitle" />
                ) : (
                    <AdminNoticeProvider key={account.id}>
                        <div className="aw-layout">
                            <AdminNavigation tab={tab} />
                            <div className="aw-content">
                                <AdminContent tab={tab} />
                            </div>
                        </div>
                    </AdminNoticeProvider>
                )}
            </div>
        </div>
    );
}
