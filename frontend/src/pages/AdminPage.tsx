import { RecordHeading } from '../admin/RecordHeading';
import { PublicId } from '../components/PublicId';
import { AdminPromotions } from '../promotions/PromotionPanels';
import { Statistics } from '../admin/Statistics';
import { Commissions } from '../admin/Commissions';
import { AdminBalances } from '../admin/Balances';
import { Catalogs } from '../admin/Catalogs';
import { AdminReviews } from '../admin/Reviews';
import { CancellationReviews } from '../admin/CancellationReviews';
import { AdminVehicles } from '../admin/Vehicles';
import { useEffect } from 'react';
import { Link, useSearchParams } from 'react-router';
import {
    AdminNavigation,
    AdminLink,
    AdminSearch,
    RecordWorkspace,
    FilterTabs,
    FilterFacets,
    adminTabs,
    type AdminTab,
} from '../admin/Workspace';
import '../admin/workspace.css';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { Page } from '../types';
import { DateTime, Guest, ListingAmounts, State } from '../components/ui';

import { listingPlace, type UserRow, type Listing, type OrderRow, type AdminAction } from '../admin/types';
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
import { ActionRows, balanceOwner } from '../admin/ActionRows';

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
    'CONFIRMED',
    'COMPLETED',
    'WAITING_PRICE',
    'CANCELLED',
    'PENDING',
    'PRICE_OFFERED',
    'DRIVER_SELECTED',
    'ACCEPTED',
    'REJECTED',
    'CLOSED',
];
const actionGroups = [
    ['restrictions', ['RESTRICTION_APPLIED', 'RESTRICTION_LIFTED']],
    ['records', ['LISTING_REMOVED', 'ORDER_CANCELLED']],
    ['moderation', ['COMPLAINT_REVIEWED', 'COMPLAINT_CLOSED', 'REVIEW_HIDDEN']],
    ['balances', ['BALANCE_TOPPED_UP', 'BALANCE_ADJUSTED']],
    ['promotions', ['PROMOTION_TARIFF_CHANGED', 'PROMOTION_DISABLED']],
    ['catalog', ['CATALOG_ITEM_CREATED', 'CATALOG_ITEM_UPDATED', 'CATALOG_ITEM_DELETED']],
    ['vehicles', ['VEHICLE_RESTRICTED', 'VEHICLE_RESTRICTION_LIFTED']],
    ['chat', ['CHAT_VIEWED']],
] as const;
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
    'targetType',
    'targetId',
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
        case 'vehicles':
            return <AdminVehicles />;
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
                            ...(tab === 'orders' ? orderStatuses : listingStatuses).map(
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
                    <FilterFacets
                        key={tab}
                        onChange={update}
                        groups={[
                            {
                                key: 'type',
                                label: t('admin.kind'),
                                value: filter.type || '',
                                options: [
                                    ['', t('admin.all')],
                                    ...(tab === 'orders' ? orderTypes : listingTypes).map(
                                        (v) => [v, t('admin.kinds.' + v)] as const,
                                    ),
                                ],
                            },
                            ...(tab === 'listings'
                                ? [
                                      {
                                          key: 'removed',
                                          label: t('admin.visibility'),
                                          value: filter.removed || '',
                                          options: [
                                              ['', t('admin.all')],
                                              ['false', t('admin.notRemoved')],
                                              ['true', t('admin.removed')],
                                          ] as const,
                                      },
                                  ]
                                : []),
                        ]}
                    />
                </>
            )}
            {tab === 'actions' && (
                <div className="aw-action-filters" role="group" aria-label={t('admin.action')}>
                    <button type="button" aria-pressed={!filter.action} onClick={() => update('action', '')}>
                        {t('admin.all')}
                    </button>
                    {actionGroups.map(([group, actions]) => (
                        <div key={group} role="group" aria-label={t('adminWorkspace.actionGroups.' + group)}>
                            <strong>{t('adminWorkspace.actionGroups.' + group)}</strong>
                            <div>
                                {actions.map((action) => (
                                    <button
                                        type="button"
                                        key={action}
                                        title={t('admin.actions.' + action)}
                                        aria-pressed={filter.action === action}
                                        onClick={() =>
                                            update('action', filter.action === action ? '' : action)
                                        }
                                    >
                                        {t('adminWorkspace.actionButtons.' + action)}
                                    </button>
                                ))}
                            </div>
                        </div>
                    ))}
                </div>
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
                        title: listingPlace(item),
                        meta: (
                            <>
                                {item.publicId && '#' + item.publicId + ' · '}
                                {t('admin.kinds.' + item.type)} · <ListingAmounts item={item} />
                            </>
                        ),
                        value: <AdminStatus value={item.status} />,
                        icon: tab === 'orders' ? 'inbox' : 'megaphone',
                    };
                const owner = balanceOwner(item);
                return {
                    id: item.id,
                    title: t('admin.actions.' + item.action),
                    meta: owner
                        ? item.admin.name + ' → ' + t('admin.balanceOwner') + ': ' + owner
                        : item.admin.name,
                    value: <DateTime value={item.createdAt} />,
                    icon: 'history',
                };
            }}
            detail={(id, item, kind) => {
                if (tab === 'users') return <UserDetails id={id} />;
                if (tab === 'orders' && kind) return <OrderDetails type={kind} id={id} />;
                if (item && 'author' in item) return <ListingDetails item={item} />;
                if (tab === 'listings' && listingTypes.includes(kind))
                    return <ListingRecord type={kind} id={id} />;
                if (item && 'action' in item) return <ActionRows items={[item]} record />;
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
function listingVisibility(item: Listing) {
    if (item.visibleInSearch) return 'admin.visible';
    if (item.removed) return 'adminWorkspace.hiddenByAdmin';
    if (item.status === 'CANCELLED') return 'adminWorkspace.hiddenCancelled';
    if (item.authorRestricted) return 'adminWorkspace.hiddenByRestriction';
    return 'adminWorkspace.hiddenInactive';
}
function ListingRecord({ type, id }: { type: string; id: string }) {
    const result = useAdmin<Listing>(`listings/${type}/${encodeURIComponent(id)}`);
    return <Results result={result}>{(item) => <ListingDetails item={item} />}</Results>;
}

function ListingDetails({ item }: { item: Listing }) {
    const { t } = useLanguage();
    return (
        <article className="sg-card integration-card">
            <RecordHeading
                kind="listings"
                icon="megaphone"
                reference={<PublicId value={item.publicId} />}
                title={listingPlace(item)}
                status={<AdminStatus value={item.status} />}
            />
            <p>{t('admin.kinds.' + item.type)}</p>
            <p>
                <ListingAmounts item={item} />
            </p>
            <p>
                {t('adminWorkspace.listingAuthor')}{' '}
                <AdminLink to={'/admin.html?tab=users&id=' + item.author.id}>{item.author.name}</AdminLink>
            </p>
            <p>{t(listingVisibility(item))}</p>
            {item.removalReason && <p>{item.removalReason}</p>}
            {!item.removed && (
                <ReasonAction
                    label="admin.removeListing"
                    target={[item.author.name, listingPlace(item)].filter(Boolean).join(' · ')}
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
                        <div className="aw-container">
                            <div className="aw-layout">
                                <AdminNavigation tab={tab} />
                                <div className="aw-content">
                                    <AdminContent tab={tab} />
                                </div>
                            </div>
                        </div>
                    </AdminNoticeProvider>
                )}
            </div>
        </div>
    );
}
