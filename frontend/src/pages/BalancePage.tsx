import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { DateTime, Icon, State } from '../components/ui';
import { Pager } from '../admin/common';
import { useBalance } from '../balance/BalanceNotice';
import { BalanceTopUp } from '../balance/BalanceTopUp';
import { OperationDetails } from '../balance/OperationDetails';
import {
    BalanceMoney,
    operationIcon,
    operationLabel,
    operationName,
    operationPurpose,
    operationStatus,
    operationTone,
    useBalanceAmount,
    type Operation,
} from '../balance/operation';
import type { Page } from '../types';
import { SectionTitle } from '../components/SectionTitle';

const filters = ['all', 'in', 'out'];

export default function BalancePage() {
    const { account } = useSession();
    const { t } = useLanguage();
    const money = useBalanceAmount();
    const [params, setParams] = useSearchParams();
    const [topUpOpen, setTopUpOpen] = useState(false);
    const requestedPage = Number(params.get('page'));
    const page =
        Number.isSafeInteger(requestedPage) && requestedPage >= 0 && requestedPage <= 2147483647
            ? requestedPage
            : 0;
    const filter = filters.includes(params.get('filter') ?? '') ? params.get('filter')! : 'all';
    const id = params.get('id');
    const allowed = !!account?.roles.includes('DRIVER');
    const balance = useBalance();
    const list = useQuery({
        queryKey: ['balance-operations', account?.id, filter, page],
        queryFn: ({ signal }) =>
            request<Page<Operation>>(
                `/api/balance/operations?page=${page}&size=10&direction=${filter.toUpperCase()}`,
                { signal },
            ),
        enabled: allowed,
    });

    function listParams(next: { page?: number; filter?: string; id?: string }) {
        const result = new URLSearchParams();
        const origin = params.get('returnTo');
        if (origin) result.set('returnTo', origin);
        const nextFilter = next.filter ?? filter;
        const nextPage = next.page ?? page;
        if (nextPage > 0) result.set('page', String(nextPage));
        if (nextFilter !== 'all') result.set('filter', nextFilter);
        if (next.id) result.set('id', next.id);
        return result;
    }

    if (!allowed) return <State state="error" title="errors.forbidden" />;
    const amount = balance.data ? money(balance.data.amount) : null;
    return (
        <div className="sg-page balance-page-wrap">
            <section className="sg-container account-section balance-page">
                <SectionTitle fallback="/profile.html">{t('balance.title')}</SectionTitle>
                {balance.isPending ? (
                    <State />
                ) : balance.isError ? (
                    <State state="error" retry={() => void balance.refetch()} />
                ) : (
                    <section className="balance-hero">
                        <div className="balance-summary">
                            <div className="balance-summary__amount">
                                <p>{t('balance.current')}</p>
                                <p
                                    className={`balance-summary__value${balance.data.restricted ? ' is-negative' : ''}`}
                                >
                                    {amount?.amount} <span>{amount?.unit}</span>
                                </p>
                            </div>
                            <span className="balance-summary__icon" aria-hidden="true">
                                <Icon name="wallet" size={20} />
                            </span>
                            <button
                                type="button"
                                className="balance-summary__top-up"
                                onClick={() => setTopUpOpen(true)}
                            >
                                {t('balanceUi.topUp')}
                            </button>
                            {balance.data.restricted && (
                                <p className="balance-summary__debt" role="status">
                                    {t('balance.debtText')}
                                </p>
                            )}
                        </div>
                        <p className="balance-help">
                            <span className="balance-help__icon" aria-hidden="true">
                                <Icon name="info" size={18} />
                            </span>
                            <span>{t('balance.help')}</span>
                        </p>
                    </section>
                )}
                <div className="balance-history-head">
                    <h2>{t('balance.history')}</h2>
                    <div className="balance-chips" role="group" aria-label={t('balanceUi.filtersLabel')}>
                        {filters.map((name) => (
                            <button
                                key={name}
                                type="button"
                                className={`balance-chip${filter === name ? ' is-active' : ''}`}
                                aria-pressed={filter === name}
                                onClick={() => setParams(listParams({ filter: name, page: 0 }))}
                            >
                                {t(`balanceUi.filters.${name}`)}
                            </button>
                        ))}
                    </div>
                </div>
                {list.isPending ? (
                    <State />
                ) : list.isError ? (
                    <State state="error" retry={() => void list.refetch()} />
                ) : (
                    <>
                        {!list.data.items.length && (
                            <State
                                state="empty"
                                title={filter === 'all' ? 'balance.empty' : `balanceUi.empty.${filter}`}
                                text="balance.emptyText"
                            />
                        )}
                        {list.data.items.length > 0 && (
                            <div className="balance-rows">
                                {list.data.items.map((operation) => (
                                    <OperationRow
                                        key={operation.id}
                                        operation={operation}
                                        to={`/balance.html?${listParams({ id: operation.id })}`}
                                    />
                                ))}
                            </div>
                        )}
                        <Pager
                            page={page}
                            data={list.data}
                            setPage={(next) => setParams(listParams({ page: next }))}
                        />
                    </>
                )}
            </section>
            {id && <OperationDetails key={id} id={id} onClose={() => setParams(listParams({}))} />}
            {topUpOpen && (
                <BalanceTopUp
                    key={account?.id}
                    onClose={() => setTopUpOpen(false)}
                    onCompleted={() => setParams(listParams({ page: 0, filter: 'all' }))}
                />
            )}
        </div>
    );
}

function OperationRow({ operation, to }: { operation: Operation; to: string }) {
    const { t } = useLanguage();
    const status = operationStatus(operation);
    const positive = Number(operation.amount) > 0;
    return (
        <article className="balance-row">
            <span className={`balance-icon balance-icon--${operationTone(operation)}`} aria-hidden="true">
                <Icon name={operationIcon(operation)} size={20} />
            </span>
            <h3 className="balance-row__title">
                <span className="balance-row__name">{t(operationName(operation))}</span>
                <span className="balance-row__type">{t(`balanceUi.types.${operation.type}`)}</span>
            </h3>
            <p className="balance-row__purpose">{t(operationPurpose(operation))}</p>
            <p className="balance-row__date">
                <DateTime value={operation.createdAt} />
            </p>
            <div className="balance-row__sum">
                <strong className={positive ? 'is-positive' : undefined}>
                    <BalanceMoney value={operation.amount} signed />
                </strong>
                <span className="balance-row__status">{t(`balanceUi.statuses.${status}`)}</span>
            </div>
            <div className="balance-row__foot">
                <span className={`balance-label balance-label--${operationTone(operation)}`}>
                    {t(operationLabel(operation))}
                </span>
                <Link className="balance-row__more" to={to}>
                    {t('balance.details')}
                    <Icon name="chevron-right" size={18} />
                </Link>
            </div>
        </article>
    );
}
