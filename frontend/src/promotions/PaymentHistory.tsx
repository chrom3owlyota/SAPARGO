import { useState } from 'react';
import { Link, useLocation } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { query, request } from '../api';
import { useLanguage } from '../i18n';
import { PublicId } from '../components/PublicId';
import { DateTime, Money, State } from '../components/ui';
import { Pager } from '../admin/common';
import type { Page } from '../types';
import type { Payment } from './api';
import { sectionLink } from '../navigation/sectionReturn';

export function PaymentHistory({ id, admin = false }: { id: string; admin?: boolean }) {
    const { t } = useLanguage();
    const location = useLocation();
    const [page, setPage] = useState(0);
    const result = useQuery({
        queryKey: ['promotions', 'payments', admin, id, page],
        queryFn: ({ signal }) =>
            request<Page<Payment>>(
                query(`/api/${admin ? 'admin/' : ''}promotions/${id}/payments`, { page, size: 10 }),
                { signal },
            ),
    });
    if (result.isPending) return <State />;
    if (result.isError) return <State state="error" retry={() => void result.refetch()} />;
    return (
        <div className="promo-attempts">
            {!result.data.items.length && <p className="sg-muted">{t('promotion.checkout.noPayments')}</p>}
            <ul className="promo-attempt-list">
                {result.data.items.map((payment) => (
                    <li key={payment.id} className="promo-attempt">
                        <div className="promo-attempt-heading">
                            <span>
                                {t(
                                    `promotion.checkout.${payment.outcome === 'SUCCESS' ? 'success' : 'failure'}`,
                                )}
                            </span>
                            <Money value={payment.amount} />
                        </div>
                        <p>
                            {t(`promotion.paymentMethods.${payment.method}`)} ·{' '}
                            <DateTime value={payment.createdAt} />
                        </p>
                        {payment.failureCode && (
                            <p className="promo-history-failure">{t(`errors.${payment.failureCode}`)}</p>
                        )}
                        {payment.legacy && <p>{t('promotion.checkout.legacy')}</p>}
                        <div className="promo-attempt-links">
                            <PublicId
                                value={payment.id}
                                displayValue={payment.id.slice(0, 5)}
                                copyValue={payment.id}
                            />
                            {payment.balanceOperationId && (
                                <Link
                                    to={
                                        admin
                                            ? `/admin.html?tab=balances&id=${payment.ownerId}&operation=${payment.balanceOperationId}`
                                            : sectionLink(
                                                  `/balance.html?id=${payment.balanceOperationId}`,
                                                  location,
                                              )
                                    }
                                >
                                    {t('balance.operation')}
                                </Link>
                            )}
                        </div>
                    </li>
                ))}
            </ul>
            <Pager page={page} data={result.data} setPage={setPage} />
        </div>
    );
}
