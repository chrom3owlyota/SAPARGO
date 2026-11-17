import { PublicId } from '../components/PublicId';
import { AdminLink } from './Workspace';
import { Link } from 'react-router';
import { useLanguage } from '../i18n';
import { DateTime, Money } from '../components/ui';

import type { History, OrderDetail } from './types';
import { AdminStatus, useAdmin, Results, ReasonAction } from './common';
import { ActionRows } from './ActionRows';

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
    return (
        <Results result={result}>
            {(order) => (
                <div className="integration-list">
                    <section className="sg-card integration-card">
                        <small>{t(`admin.kinds.${order.type}`)}</small>
                        <h2>
                            {order.conditions.from?.label ||
                                order.conditions.area?.label ||
                                t('admin.tabs.orders')}
                            {order.conditions.to && ' → ' + order.conditions.to.label}
                        </h2>
                        <PublicId value={order.publicId} />
                        <AdminStatus value={order.status} />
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
