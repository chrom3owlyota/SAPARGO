import { ServicePaymentLink, type ServicePayment } from '../promotions/ServicePaymentLink';
import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { DateTime, Money, State } from '../components/ui';
import { BackLink } from '../components/Back';
import { Pager } from '../admin/common';
import { useBalance } from '../balance/BalanceNotice';
import { BalanceTopUp } from '../balance/BalanceTopUp';
import type { Page } from '../types';
import { SectionTitle } from '../components/SectionTitle';
import { withSectionReturn } from '../navigation/sectionReturn';

interface Operation extends ServicePayment {
    id: string;
    type: 'TOP_UP' | 'COMMISSION' | 'ADJUSTMENT' | 'REFUND' | 'SERVICE_PAYMENT';
    amount: string | number;
    balanceAfter: string | number;
    reason: string;
    orderType: string | null;
    orderId: string | null;
    orderLink: string | null;
    orderAmount: string | number | null;
    commissionPercent: string | number | null;
    commissionEnabled: boolean | null;
    createdAt: string;
}

export default function BalancePage() {
    const { account } = useSession();
    const { t } = useLanguage();
    const [params, setParams] = useSearchParams();
    const [topUpOpen, setTopUpOpen] = useState(false);
    const requestedPage = Number(params.get('page'));
    const page =
        Number.isSafeInteger(requestedPage) && requestedPage >= 0 && requestedPage <= 2147483647
            ? requestedPage
            : 0;
    const id = params.get('id');
    const listParams = (values: Record<string, string>) => {
        const next = new URLSearchParams(values);
        const origin = params.get('returnTo');
        if (origin) next.set('returnTo', origin);
        return next;
    };
    const allowed = !!account?.roles.includes('DRIVER');
    const balance = useBalance();
    const list = useQuery({
        queryKey: ['balance-operations', account?.id, page],
        queryFn: ({ signal }) =>
            request<Page<Operation>>(`/api/balance/operations?page=${page}&size=10`, { signal }),
        enabled: allowed && !id,
    });
    const detail = useQuery({
        queryKey: ['balance-operation', account?.id, id],
        queryFn: ({ signal }) =>
            request<Operation>(`/api/balance/operations/${encodeURIComponent(id!)}`, { signal }),
        enabled: allowed && !!id,
    });
    if (!allowed) return <State state="error" title="errors.forbidden" />;
    return (
        <div className="sg-page">
            <section className="sg-container account-section balance-page">
                <SectionTitle fallback="/profile.html">{t('balance.title')}</SectionTitle>
                {balance.isPending ? (
                    <State />
                ) : balance.isError ? (
                    <State state="error" retry={() => void balance.refetch()} />
                ) : (
                    <section className="sg-card balance-summary">
                        <p>{t('balance.current')}</p>
                        <p
                            className={`balance-amount${balance.data.restricted ? ' balance-amount--negative' : ''}`}
                        >
                            <Money value={balance.data.amount} />
                        </p>
                        <button
                            type="button"
                            className="sg-btn sg-btn--primary"
                            onClick={() => setTopUpOpen(true)}
                        >
                            {t('balance.topUp')}
                        </button>
                        <p className="sg-hint">{t('balance.help')}</p>
                        {balance.data.restricted && <p role="status">{t('balance.debtText')}</p>}
                    </section>
                )}
                <h2>{t(id ? 'balance.operation' : 'balance.history')}</h2>
                {id ? (
                    <>
                        <BackLink
                            className="sg-inline-action"
                            to={withSectionReturn(`/balance.html?page=${page}`, params)}
                        />
                        {detail.isPending ? (
                            <State />
                        ) : detail.isError ? (
                            <State state="error" retry={() => void detail.refetch()} />
                        ) : (
                            <OperationCard operation={detail.data} details />
                        )}
                    </>
                ) : list.isPending ? (
                    <State />
                ) : list.isError ? (
                    <State state="error" retry={() => void list.refetch()} />
                ) : (
                    <>
                        {!list.data.items.length && (
                            <State state="empty" title="balance.empty" text="balance.emptyText" />
                        )}
                        <div className="balance-list">
                            {list.data.items.map((operation) => (
                                <OperationCard key={operation.id} operation={operation} page={page} />
                            ))}
                        </div>
                        <Pager
                            page={page}
                            data={list.data}
                            setPage={(next) => setParams(listParams({ page: String(next) }))}
                        />
                    </>
                )}
            </section>
            {topUpOpen && (
                <BalanceTopUp
                    key={account?.id}
                    onClose={() => setTopUpOpen(false)}
                    onCompleted={() => setParams(listParams({}))}
                />
            )}
        </div>
    );
}

function OperationCard({
    operation,
    page = 0,
    details = false,
}: {
    operation: Operation;
    page?: number;
    details?: boolean;
}) {
    const { t } = useLanguage();
    const [params] = useSearchParams();
    return (
        <article className="sg-card balance-operation">
            <div className="balance-operation-heading">
                <h3>{t(`balance.types.${operation.type}`)}</h3>
                <strong>
                    <Money value={operation.amount} />
                </strong>
            </div>
            <p className="sg-muted">
                <DateTime value={operation.createdAt} />
            </p>
            <p>
                {operation.reason === 'ORDER_COMPLETED'
                    ? t('balance.completed')
                    : operation.reason === 'PROMOTION_PAYMENT'
                      ? t('balance.promotionPayment')
                      : operation.reason === 'DEMO_CARD_TOP_UP'
                        ? t('balance.cardTopUp')
                        : operation.reason}
            </p>
            {operation.type === 'COMMISSION' && (
                <p className="sg-hint">
                    {operation.commissionEnabled
                        ? `${t('balance.rate')}: ${operation.commissionPercent}%`
                        : t('balance.disabled')}
                </p>
            )}
            {details && (
                <dl className="balance-details">
                    {operation.orderAmount != null && (
                        <div>
                            <dt>{t('balance.orderAmount')}</dt>
                            <dd>
                                <Money value={operation.orderAmount} />
                            </dd>
                        </div>
                    )}
                    <div>
                        <dt>{t('balance.after')}</dt>
                        <dd>
                            <Money value={operation.balanceAfter} />
                        </dd>
                    </div>
                </dl>
            )}
            <ServicePaymentLink operation={operation} />
            <div className="balance-links">
                {operation.orderLink && (
                    <Link className="sg-inline-action" to={operation.orderLink}>
                        {t('balance.order')}
                    </Link>
                )}
                {!details && (
                    <Link
                        className="sg-inline-action"
                        to={withSectionReturn(`/balance.html?id=${operation.id}&page=${page}`, params)}
                    >
                        {t('balance.details')}
                    </Link>
                )}
            </div>
        </article>
    );
}
