import { Link, useLocation } from 'react-router';
import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { DateTime, State } from './ui';
import { sectionLink } from '../navigation/sectionReturn';

interface History {
    status: string;
    changedAt: string;
    byAdmin: boolean;
    reason: string | null;
}
export function OrderHistory({ type, id }: { type: string; id: string }) {
    const { t } = useLanguage();
    const location = useLocation();
    const { account } = useSession();
    const [open, setOpen] = useState(false);
    const result = useQuery({
        queryKey: ['order-history', account?.id, type, id],
        enabled: open && !!account,
        queryFn: ({ signal }) =>
            request<{ canComplain: boolean; adminCancellationReason: string | null; history: History[] }>(
                `/api/orders/${type}/${id}/history`,
                { signal },
            ),
    });
    return (
        <details className="order-history" onToggle={(event) => setOpen(event.currentTarget.open)}>
            <summary className="sg-inline-action">{t('admin.orderHistory')}</summary>
            {open &&
                (result.isPending ? (
                    <State />
                ) : result.isError ? (
                    <State state="error" retry={() => void result.refetch()} />
                ) : (
                    <>
                        {result.data.canComplain && (
                            <Link
                                className="sg-inline-action"
                                to={sectionLink(
                                    `/complaints.html?new=1&orderType=${type}&orderId=${id}`,
                                    location,
                                )}
                            >
                                {t('complaints.new')}
                            </Link>
                        )}
                        <ol className="admin-timeline">
                            {result.data.history.map((item, index) => (
                                <li key={`${item.changedAt}:${index}`}>
                                    <strong>{t(`moderation.statuses.${item.status}`)}</strong> ·{' '}
                                    <DateTime value={item.changedAt} />
                                    {item.byAdmin && (
                                        <p>
                                            {t('admin.byAdmin')}: {item.reason}
                                        </p>
                                    )}
                                </li>
                            ))}
                        </ol>
                    </>
                ))}
        </details>
    );
}
