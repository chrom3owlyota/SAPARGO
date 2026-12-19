import { RecordHeading } from './RecordHeading';
import { PublicId } from '../components/PublicId';
import { AdminLink, adminListingUrl } from './Workspace';
import { useLanguage } from '../i18n';
import { DateTime, ListingPrice } from '../components/ui';

import type { History, OrderDetail } from './types';
import { AdminStatus, useAdmin, Results, ReasonAction } from './common';
import { ActionRows } from './ActionRows';
import { listingTypes } from '../promotions/api';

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
export function OrderDetails({ type, id }: { type: string; id: string }) {
    const { t } = useLanguage();
    const result = useAdmin<OrderDetail>(`orders/${encodeURIComponent(type)}/${encodeURIComponent(id)}`);
    const listing = new URLSearchParams(result.data?.link.split('?')[1]);
    const listingType = listingTypes[listing.get('type') || ''];
    const listingId = listing.get('id');
    const listingUrl = listingType && listingId ? adminListingUrl(listingType, listingId) : null;
    return (
        <Results result={result}>
            {(order) => (
                <div className="integration-list">
                    <section className="sg-card integration-card">
                        <RecordHeading
                            kind="orders"
                            icon="inbox"
                            reference={<PublicId value={order.publicId} />}
                            title={
                                (order.conditions.from?.label ||
                                    order.conditions.area?.label ||
                                    t('admin.tabs.orders')) +
                                (order.conditions.to ? ' → ' + order.conditions.to.label : '')
                            }
                            status={<AdminStatus value={order.status} />}
                        />
                        <p>{t('admin.kinds.' + order.type)}</p>
                        {(order.conditions.departureAt || order.conditions.date) && (
                            <p>
                                <DateTime value={(order.conditions.departureAt || order.conditions.date)!} />
                            </p>
                        )}
                        <p>
                            <ListingPrice value={order.conditions.price} />
                        </p>
                        {order.conditions.description && <p>{order.conditions.description}</p>}
                        {order.conditions.comment && <p>{order.conditions.comment}</p>}
                    </section>
                    <section className="sg-card integration-card">
                        <h2>{t('admin.participants')}</h2>
                        {order.participants.map((person) => (
                            <div className="admin-history" key={person.id}>
                                <AdminLink to={`/admin.html?tab=users&id=${person.id}`}>
                                    {person.name}
                                </AdminLink>
                                <p>
                                    {t(`admin.participantRoles.${person.role}`)} · {person.email} ·{' '}
                                    {person.phone}
                                </p>
                                {person.activeRestrictions.map((entry) => (
                                    <p key={entry.id}>
                                        {t(`moderation.types.${entry.type}`)}: {entry.reason}
                                    </p>
                                ))}
                            </div>
                        ))}
                    </section>
                    <section className="sg-card integration-card">
                        <h3>{t('adminWorkspace.recordActions')}</h3>
                        {listingUrl && <AdminLink to={listingUrl}>{t('promotion.openListing')}</AdminLink>}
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
