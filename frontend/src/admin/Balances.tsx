import { useRef, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useQueryClient } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { DateTime, Field, FormError, Modal, Money, State } from '../components/ui';
import type { Page } from '../types';
import type { AdminAction, RestrictionRow } from './types';
import { ActionRows } from './ActionRows';
import { Pager, Results, useAdmin } from './common';

const signs = ['NEGATIVE', 'ZERO', 'POSITIVE'];
const operationTypes = ['TOP_UP', 'ADJUSTMENT', 'COMMISSION', 'REFUND'];
const MAX_CENTS = 100000000000;

interface Driver {
    id: string;
    name: string;
    email: string;
    phone: string | null;
}
interface BalanceRow {
    driver: Driver;
    amount: string;
    negative: boolean;
    lastChangedAt: string | null;
}
interface BalancePage extends Page<BalanceRow> {
    negativeCount: number;
}
interface DriverBalance {
    driver: Driver;
    amount: string;
    currency: string;
    negative: boolean;
    canTakeNewOrders: boolean;
    lastChangedAt: string | null;
    operationsCount: number;
    activeRestrictions: RestrictionRow[];
}
interface Operation {
    id: string;
    type: string;
    amount: string;
    balanceBefore: string;
    balanceAfter: string;
    reason: string;
    orderType: string | null;
    orderId: string | null;
    orderLink: string | null;
    orderAmount: string | null;
    commissionPercent: string | null;
    commissionEnabled: boolean | null;
    createdBy: { id: string; name: string } | null;
    correctsOperationId: string | null;
    createdAt: string;
}
type Mode = { kind: 'TOP_UP' } | { kind: 'ADJUSTMENT'; corrects?: Operation };

function toCents(value: string) {
    const normalized = value.trim().replace(',', '.');
    if (!/^\d{1,10}(\.\d{1,2})?$/.test(normalized)) return null;
    const [whole, fraction = ''] = normalized.split('.');
    return Number(whole) * 100 + Number(fraction.padEnd(2, '0'));
}
function fromCents(cents: number) {
    const sign = cents < 0 ? '-' : '';
    const absolute = Math.abs(cents);
    return `${sign}${Math.floor(absolute / 100)}.${String(absolute % 100).padStart(2, '0')}`;
}
function amountCents(value: string) {
    const negative = value.startsWith('-');
    const cents = toCents(negative ? value.slice(1) : value) ?? 0;
    return negative ? -cents : cents;
}

export function AdminBalances() {
    const { t } = useLanguage();
    const [params, setParams] = useSearchParams();
    const id = params.get('id');
    const page = Math.max(0, Number(params.get('page')) || 0);
    const sign = signs.includes(params.get('sign') ?? '') ? params.get('sign')! : '';
    const sort = params.get('sort') === 'amount,desc' ? 'amount,desc' : 'amount,asc';
    function update(name: string, value: string) {
        const next = new URLSearchParams(params);
        next.delete('page');
        next.delete('id');
        value ? next.set(name, value) : next.delete(name);
        setParams(next);
    }
    if (id) {
        const back = new URLSearchParams(params);
        ['id', 'opType', 'from', 'to', 'opPage', 'operation'].forEach((key) => back.delete(key));
        return (
            <>
                <Link className="sg-inline-action" to={`/admin.html?${back}`}>
                    {t('common.back')}
                </Link>
                <BalanceDetails key={id} id={id} />
            </>
        );
    }
    return (
        <section className="admin-settings">
            <form
                className="sg-card integration-card admin-review-filters"
                onSubmit={(event) => {
                    event.preventDefault();
                    update('q', String(new FormData(event.currentTarget).get('q') || '').trim());
                }}
            >
                <Field id="balance-search" label="adminBalances.search">
                    <input
                        key={params.get('q') || ''}
                        id="balance-search"
                        name="q"
                        type="search"
                        className="sg-input"
                        maxLength={100}
                        defaultValue={params.get('q') || ''}
                    />
                    <button className="sg-btn sg-btn--outline">{t('search.submit')}</button>
                </Field>
                <Field id="balance-sign" label="adminBalances.sign">
                    <select
                        id="balance-sign"
                        className="sg-select"
                        value={sign}
                        onChange={(event) => update('sign', event.target.value)}
                    >
                        <option value="">{t('admin.all')}</option>
                        {signs.map((value) => (
                            <option key={value} value={value}>
                                {t(`adminBalances.signs.${value}`)}
                            </option>
                        ))}
                    </select>
                </Field>
                <Field id="balance-sort" label="adminBalances.sort">
                    <select
                        id="balance-sort"
                        className="sg-select"
                        value={sort}
                        onChange={(event) => update('sort', event.target.value)}
                    >
                        <option value="amount,asc">{t('adminBalances.sortAsc')}</option>
                        <option value="amount,desc">{t('adminBalances.sortDesc')}</option>
                    </select>
                </Field>
                <button
                    type="button"
                    className="sg-btn sg-btn--outline"
                    onClick={() => setParams({ tab: 'balances' })}
                >
                    {t('adminSettings.reset')}
                </button>
            </form>
            <BalanceList filters={{ q: params.get('q') || '', sign, sort }} page={page} />
        </section>
    );
}

function BalanceList({ filters, page }: { filters: Record<string, string>; page: number }) {
    const { t } = useLanguage();
    const [params, setParams] = useSearchParams();
    const result = useAdmin<BalancePage>('balances', { ...filters, page, size: 20 });
    return (
        <>
            <Results result={result}>
                {(data) => (
                    <>
                        <p className="sg-hint" role="status">
                            {t('adminBalances.negativeCount', { count: data.negativeCount })}
                        </p>
                        {!data.items.length ? (
                            <State state="empty" title="adminBalances.empty" />
                        ) : (
                            <div className="integration-list">
                                {data.items.map((item) => {
                                    const details = new URLSearchParams(params);
                                    details.set('id', item.driver.id);
                                    const amountClass = item.negative
                                        ? 'balance-amount balance-amount--negative'
                                        : 'balance-amount';
                                    return (
                                        <article className="sg-card integration-card" key={item.driver.id}>
                                            <div className="balance-operation-heading">
                                                <h2>
                                                    <Link to={`/admin.html?${details}`}>
                                                        {item.driver.name}
                                                    </Link>
                                                </h2>
                                                <strong className={amountClass}>
                                                    <Money value={item.amount} />
                                                </strong>
                                            </div>
                                            <p className="sg-muted">
                                                {item.driver.email} ·{' '}
                                                {item.driver.phone || t('admin.noPhone')}
                                            </p>
                                            <p className="sg-muted">ID: {item.driver.id}</p>
                                            <p className="sg-muted">
                                                {t('adminBalances.lastChanged')}:{' '}
                                                {item.lastChangedAt ? (
                                                    <DateTime value={item.lastChangedAt} />
                                                ) : (
                                                    t('adminBalances.never')
                                                )}
                                            </p>
                                        </article>
                                    );
                                })}
                            </div>
                        )}
                    </>
                )}
            </Results>
            <Pager
                page={page}
                data={result.data}
                setPage={(value) => {
                    const next = new URLSearchParams(params);
                    next.set('page', String(value));
                    setParams(next);
                }}
            />
        </>
    );
}

function BalanceDetails({ id }: { id: string }) {
    const { t } = useLanguage();
    const result = useAdmin<DriverBalance>(`balances/${id}`);
    const [mode, setMode] = useState<Mode | null>(null);
    const [notice, setNotice] = useState('');
    return (
        <Results result={result}>
            {(balance) => (
                <section className="admin-settings">
                    <article className="sg-card integration-card">
                        <h2>
                            <Link to={`/admin.html?tab=users&id=${balance.driver.id}`}>
                                {balance.driver.name}
                            </Link>
                        </h2>
                        <p className="sg-muted">
                            {balance.driver.email} · {balance.driver.phone || t('admin.noPhone')}
                        </p>
                        <p>{t('balance.current')}</p>
                        <p className={`balance-amount${balance.negative ? ' balance-amount--negative' : ''}`}>
                            <Money value={balance.amount} />
                        </p>
                        <p>
                            {t(
                                balance.canTakeNewOrders
                                    ? 'adminBalances.available'
                                    : balance.negative
                                      ? 'adminBalances.blockedByDebt'
                                      : 'adminBalances.blockedByRestriction',
                            )}
                        </p>
                        {balance.activeRestrictions.map((restriction) => (
                            <p className="sg-alert sg-alert--warning" key={restriction.id}>
                                {t(`moderation.types.${restriction.type}`)}: {restriction.reason}
                            </p>
                        ))}
                        <p className="sg-muted">
                            {t('adminBalances.lastChanged')}:{' '}
                            {balance.lastChangedAt ? (
                                <DateTime value={balance.lastChangedAt} />
                            ) : (
                                t('adminBalances.never')
                            )}{' '}
                            · {t('adminBalances.operationsCount', { count: balance.operationsCount })}
                        </p>
                        <div className="integration-row">
                            <button
                                className="sg-btn sg-btn--primary"
                                onClick={() => setMode({ kind: 'TOP_UP' })}
                            >
                                {t('adminBalances.topUp')}
                            </button>
                            <button
                                className="sg-btn sg-btn--outline"
                                onClick={() => setMode({ kind: 'ADJUSTMENT' })}
                            >
                                {t('adminBalances.adjust')}
                            </button>
                        </div>
                        {notice && (
                            <p className="sg-alert sg-alert--success" role="status">
                                {notice}
                            </p>
                        )}
                    </article>
                    <Operations
                        driverId={id}
                        onCorrect={(operation) => setMode({ kind: 'ADJUSTMENT', corrects: operation })}
                    />
                    {mode && (
                        <BalanceForm
                            key={`${mode.kind}:${mode.kind === 'ADJUSTMENT' ? mode.corrects?.id ?? '' : ''}`}
                            mode={mode}
                            balance={balance}
                            onClose={() => setMode(null)}
                            onDone={(operation) => {
                                setNotice(
                                    t('adminBalances.done', {
                                        amount: operation.amount,
                                        balance: operation.balanceAfter,
                                    }),
                                );
                                setMode(null);
                            }}
                        />
                    )}
                </section>
            )}
        </Results>
    );
}

function Operations({
    driverId,
    onCorrect,
}: {
    driverId: string;
    onCorrect: (operation: Operation) => void;
}) {
    const { t } = useLanguage();
    const [params, setParams] = useSearchParams();
    const type = operationTypes.includes(params.get('opType') ?? '') ? params.get('opType')! : '';
    const from = params.get('from') || '';
    const to = params.get('to') || '';
    const page = Math.max(0, Number(params.get('opPage')) || 0);
    const selected = params.get('operation');
    const invalidPeriod = !!from && !!to && from > to;
    const result = useAdmin<Page<Operation>>(`balances/${driverId}/operations`, {
        type,
        from,
        to: invalidPeriod ? '' : to,
        page,
        size: 20,
    });
    function update(name: string, value: string) {
        const next = new URLSearchParams(params);
        next.delete('opPage');
        next.delete('operation');
        value ? next.set(name, value) : next.delete(name);
        setParams(next);
    }
    return (
        <section className="admin-settings-group">
            <h2>{t('balance.history')}</h2>
            <div className="sg-card integration-card admin-review-filters">
                <Field id="operation-type" label="adminBalances.operationType">
                    <select
                        id="operation-type"
                        className="sg-select"
                        value={type}
                        onChange={(event) => update('opType', event.target.value)}
                    >
                        <option value="">{t('admin.all')}</option>
                        {operationTypes.map((value) => (
                            <option key={value} value={value}>
                                {t(`balance.types.${value}`)}
                            </option>
                        ))}
                    </select>
                </Field>
                <Field id="operation-from" label="adminBalances.from">
                    <input
                        id="operation-from"
                        type="date"
                        className="sg-input"
                        value={from}
                        onChange={(event) => update('from', event.target.value)}
                    />
                </Field>
                <Field
                    id="operation-to"
                    label="adminBalances.to"
                    error={invalidPeriod ? 'invalid' : undefined}
                >
                    <input
                        id="operation-to"
                        type="date"
                        className="sg-input"
                        value={to}
                        aria-invalid={invalidPeriod}
                        onChange={(event) => update('to', event.target.value)}
                    />
                </Field>
            </div>
            <Results result={result}>
                {(data) =>
                    !data.items.length ? (
                        <State state="empty" title="balance.empty" />
                    ) : (
                        <div className="balance-list">
                            {data.items.map((operation) => (
                                <OperationCard
                                    key={operation.id}
                                    operation={operation}
                                    onOpen={() => {
                                        const next = new URLSearchParams(params);
                                        next.set('operation', operation.id);
                                        setParams(next);
                                    }}
                                    onCorrect={
                                        operation.type === 'TOP_UP' || operation.type === 'ADJUSTMENT'
                                            ? () => onCorrect(operation)
                                            : undefined
                                    }
                                />
                            ))}
                        </div>
                    )
                }
            </Results>
            <Pager
                page={page}
                data={result.data}
                setPage={(value) => {
                    const next = new URLSearchParams(params);
                    next.set('opPage', String(value));
                    setParams(next);
                }}
            />
            {selected && (
                <OperationDetails
                    driverId={driverId}
                    id={selected}
                    onClose={() => {
                        const next = new URLSearchParams(params);
                        next.delete('operation');
                        setParams(next);
                    }}
                />
            )}
        </section>
    );
}

function OperationCard({
    operation,
    onOpen,
    onCorrect,
}: {
    operation: Operation;
    onOpen?: () => void;
    onCorrect?: () => void;
}) {
    const { t } = useLanguage();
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
                {operation.createdBy && ` · ${t('adminBalances.by')} ${operation.createdBy.name}`}
            </p>
            <p className="review-text">
                {operation.reason === 'ORDER_COMPLETED' ? t('balance.completed') : operation.reason}
            </p>
            <p className="sg-hint">
                {t('balance.after')}: <Money value={operation.balanceAfter} />
            </p>
            <div className="balance-links">
                {operation.orderLink && (
                    <Link className="sg-inline-action" to={operation.orderLink}>
                        {t('balance.order')}
                    </Link>
                )}
                {onOpen && (
                    <button type="button" className="sg-btn sg-btn--outline" onClick={onOpen}>
                        {t('balance.details')}
                    </button>
                )}
                {onCorrect && (
                    <button type="button" className="sg-btn sg-btn--outline" onClick={onCorrect}>
                        {t('adminBalances.correct')}
                    </button>
                )}
            </div>
        </article>
    );
}

function OperationDetails({ driverId, id, onClose }: { driverId: string; id: string; onClose: () => void }) {
    const { t } = useLanguage();
    const result = useAdmin<{ operation: Operation; adminActions: AdminAction[] }>(
        `balances/${driverId}/operations/${id}`,
    );
    return (
        <Modal title="balance.operation" onClose={onClose}>
            <Results result={result}>
                {({ operation, adminActions }) => (
                    <div className="admin-settings">
                        <OperationCard operation={operation} />
                        <dl className="balance-details">
                            <div>
                                <dt>{t('adminBalances.before')}</dt>
                                <dd>
                                    <Money value={operation.balanceBefore} />
                                </dd>
                            </div>
                            {operation.orderAmount != null && (
                                <div>
                                    <dt>{t('balance.orderAmount')}</dt>
                                    <dd>
                                        <Money value={operation.orderAmount} />
                                    </dd>
                                </div>
                            )}
                            {operation.commissionPercent != null && (
                                <div>
                                    <dt>{t('balance.rate')}</dt>
                                    <dd>
                                        {operation.commissionEnabled
                                            ? `${operation.commissionPercent}%`
                                            : t('balance.disabled')}
                                    </dd>
                                </div>
                            )}
                            {operation.correctsOperationId && (
                                <div>
                                    <dt>{t('adminBalances.corrects')}</dt>
                                    <dd>{operation.correctsOperationId}</dd>
                                </div>
                            )}
                        </dl>
                        {adminActions.length > 0 && <ActionRows items={adminActions} />}
                    </div>
                )}
            </Results>
        </Modal>
    );
}

function BalanceForm({
    mode,
    balance,
    onClose,
    onDone,
}: {
    mode: Mode;
    balance: DriverBalance;
    onClose: () => void;
    onDone: (operation: Operation) => void;
}) {
    const { t } = useLanguage();
    const client = useQueryClient();
    const corrects = mode.kind === 'ADJUSTMENT' ? mode.corrects : undefined;
    const suggested = corrects ? -amountCents(corrects.amount) : 0;
    const [direction, setDirection] = useState<'INCREASE' | 'DECREASE'>(
        suggested < 0 ? 'DECREASE' : 'INCREASE',
    );
    const [amount, setAmount] = useState(suggested ? fromCents(Math.abs(suggested)) : '');
    const [reason, setReason] = useState('');
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [error, setError] = useState<unknown>();
    const [confirming, setConfirming] = useState(false);
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    const requestId = useRef(crypto.randomUUID());
    const title = mode.kind === 'TOP_UP' ? 'adminBalances.topUp' : 'adminBalances.adjust';
    const cents = toCents(amount);
    const decrease = mode.kind === 'ADJUSTMENT' && direction === 'DECREASE';
    const signed = cents == null ? 0 : decrease ? -cents : cents;
    const current = amountCents(balance.amount);
    function review(event: FormEvent) {
        event.preventDefault();
        const invalid: Record<string, string> = {};
        if (cents == null || cents <= 0 || cents > MAX_CENTS) invalid.amount = 'invalid_money';
        if (!reason.trim()) invalid.reason = 'required';
        setErrors(invalid);
        setError(undefined);
        if (!Object.keys(invalid).length) setConfirming(true);
    }
    async function submit() {
        if (lock.current) return;
        lock.current = true;
        setBusy(true);
        setError(undefined);
        try {
            const action = mode.kind === 'TOP_UP' ? 'top-ups' : 'adjustments';
            const result = await request<{ operation: Operation }>(
                `/api/admin/balances/${balance.driver.id}/${action}`,
                {
                    method: 'POST',
                    body: {
                        amount: fromCents(signed),
                        reason: reason.trim(),
                        requestId: requestId.current,
                        ...(mode.kind === 'ADJUSTMENT' ? { correctsOperationId: corrects?.id ?? null } : {}),
                    },
                },
            );
            await Promise.all(
                ['admin', 'balance', 'balance-operations'].map((key) =>
                    client.invalidateQueries({ queryKey: [key] }),
                ),
            );
            onDone(result.operation);
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError && Object.keys(caught.fieldErrors).length) {
                setErrors(caught.fieldErrors);
                setConfirming(false);
            }
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <Modal title={title} dismissible={!busy} onClose={onClose}>
            {confirming ? (
                <div className="sg-form admin-settings-form">
                    <p>{t('adminBalances.confirmTitle')}</p>
                    <dl className="balance-details">
                        <div>
                            <dt>{t('adminBalances.driver')}</dt>
                            <dd>
                                {balance.driver.name} · {balance.driver.email}
                            </dd>
                        </div>
                        <div>
                            <dt>{t('adminBalances.amount')}</dt>
                            <dd>
                                <Money value={fromCents(signed)} />
                            </dd>
                        </div>
                        <div>
                            <dt>{t('balance.current')}</dt>
                            <dd>
                                <Money value={balance.amount} />
                            </dd>
                        </div>
                        <div>
                            <dt>{t('adminBalances.expected')}</dt>
                            <dd>
                                <Money value={fromCents(current + signed)} />
                            </dd>
                        </div>
                        <div>
                            <dt>{t('moderation.reason')}</dt>
                            <dd className="review-text">{reason.trim()}</dd>
                        </div>
                    </dl>
                    {current + signed < 0 && (
                        <p className="sg-alert sg-alert--warning">{t('adminBalances.stillNegative')}</p>
                    )}
                    <FormError error={error} />
                    <div className="integration-row">
                        <button
                            type="button"
                            className="sg-btn sg-btn--outline"
                            disabled={busy}
                            onClick={() => setConfirming(false)}
                        >
                            {t('common.back')}
                        </button>
                        <button
                            type="button"
                            className="sg-btn sg-btn--primary"
                            disabled={busy}
                            aria-busy={busy}
                            onClick={() => void submit()}
                        >
                            {t('adminBalances.confirm')}
                        </button>
                    </div>
                </div>
            ) : (
                <form className="sg-form admin-settings-form" onSubmit={review} noValidate>
                    <p>
                        {balance.driver.name} · <Money value={balance.amount} />
                    </p>
                    {corrects && (
                        <p className="sg-hint">
                            {t('adminBalances.correcting')}: {t(`balance.types.${corrects.type}`)}{' '}
                            <Money value={corrects.amount} /> · <DateTime value={corrects.createdAt} />
                        </p>
                    )}
                    {mode.kind === 'ADJUSTMENT' && (
                        <Field id="balance-direction" label="adminBalances.direction">
                            <select
                                id="balance-direction"
                                className="sg-select"
                                value={direction}
                                onChange={(event) =>
                                    setDirection(event.target.value as 'INCREASE' | 'DECREASE')
                                }
                            >
                                <option value="INCREASE">{t('adminBalances.increase')}</option>
                                <option value="DECREASE">{t('adminBalances.decrease')}</option>
                            </select>
                        </Field>
                    )}
                    <Field
                        id="balance-amount"
                        name="amount"
                        label="adminBalances.amount"
                        error={errors.amount}
                        hint="adminBalances.amountHint"
                    >
                        <input
                            id="balance-amount"
                            className="sg-input"
                            inputMode="decimal"
                            maxLength={13}
                            value={amount}
                            aria-invalid={!!errors.amount}
                            onChange={(event) => setAmount(event.target.value)}
                        />
                    </Field>
                    <Field
                        id="balance-reason"
                        name="reason"
                        label={mode.kind === 'TOP_UP' ? 'adminBalances.basis' : 'moderation.reason'}
                        error={errors.reason}
                    >
                        <textarea
                            id="balance-reason"
                            className="sg-textarea"
                            maxLength={1000}
                            value={reason}
                            aria-invalid={!!errors.reason}
                            onChange={(event) => setReason(event.target.value)}
                        />
                    </Field>
                    <p className="sg-hint">
                        {t(mode.kind === 'TOP_UP' ? 'adminBalances.topUpHint' : 'adminBalances.adjustHint')}
                    </p>
                    <FormError error={error} />
                    <button className="sg-btn sg-btn--primary">{t('adminBalances.review')}</button>
                </form>
            )}
        </Modal>
    );
}
