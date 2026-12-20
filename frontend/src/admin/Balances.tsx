import { ServicePaymentLink, type ServicePayment } from '../promotions/ServicePaymentLink';
import { RecordHeading } from './RecordHeading';
import { DateFilter } from './DateFilter';
import { useRef, useState, type FormEvent } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router';
import { useQueryClient } from '@tanstack/react-query';
import { ApiError, query, request } from '../api';
import { useLanguage } from '../i18n';
import { DateTime, Field, FormError, Modal, Money, useMoney } from '../components/ui';
import type { Page } from '../types';
import type { AdminAction, RestrictionRow } from './types';
import { ActionRows } from './ActionRows';
import { ListEmpty, Pager, Results, useAdmin, useListParams } from './common';
import { toCents, fromCents, amountCents } from './balanceMoney';
import { AdminLink, AdminSearch, FilterTabs, RecordWorkspace } from './Workspace';
import { useSession } from '../session';
import { keepsRequest } from './balanceRequest';

const signs = ['NEGATIVE', 'ZERO', 'POSITIVE'];
const operationTypes = ['TOP_UP', 'ADJUSTMENT', 'COMMISSION', 'REFUND', 'SERVICE_PAYMENT'];
const MAX_CENTS = 100000000000n;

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
interface Operation extends ServicePayment {
    id: string;
    type: string;
    amount: string;
    balanceBefore: string;
    balanceAfter: string;
    reason: string;
    orderType: string | null;
    orderId: string | null;
    orderAmount: string | null;
    commissionPercent: string | null;
    commissionEnabled: boolean | null;
    createdBy: { id: string; name: string } | null;
    correctsOperationId: string | null;
    createdAt: string;
}

export function AdminBalances() {
    const { t } = useLanguage();
    const { params, page, size, setPage, setSize, update } = useListParams('', [
        'id',
        'operation',
        'oppage',
        'opsize',
        'opType',
        'from',
        'to',
    ]);
    const q = params.get('q') || '',
        sign = signs.find((x) => x === params.get('sign')) || '';
    const sort = params.get('sort') === 'amount,desc' ? 'amount,desc' : 'amount,asc';
    const result = useAdmin<BalancePage>('balances', { q, sign, sort, page, size });
    return (
        <RecordWorkspace
            tab="balances"
            items={result.data?.items}
            filters={
                <>
                    <AdminSearch
                        label={t('adminBalances.search')}
                        value={q}
                        onSubmit={(v) => update('q', v)}
                    />
                    <FilterTabs
                        label={t('adminBalances.sign')}
                        value={sign}
                        options={[
                            ['', t('admin.all')],
                            ...signs.map((v) => [v, t('adminBalances.signs.' + v)] as const),
                        ]}
                        onChange={(v) => update('sign', v)}
                    />
                    <FilterTabs
                        caption
                        label={t('adminBalances.sort')}
                        value={sort}
                        onChange={(v) => update('sort', v)}
                        options={[
                            ['amount,asc', t('adminBalances.sortAsc')],
                            ['amount,desc', t('adminBalances.sortDesc')],
                        ]}
                    />
                    {result.data && (
                        <small>
                            {t('adminBalances.negativeCount', { count: result.data.negativeCount })}
                        </small>
                    )}
                    {(q || sign || params.has('sort')) && (
                        <Link className="aw-reset" to="/admin.html?tab=balances">
                            {t('admin.resetFilters')}
                        </Link>
                    )}
                </>
            }
            row={(r) => ({
                id: r.driver.id,
                title: r.driver.name,
                meta: r.driver.email,
                value: (
                    <span className={r.negative ? 'balance-amount--negative' : ''}>
                        <Money value={r.amount} />
                    </span>
                ),
                icon: 'wallet',
            })}
            detail={(id) => <BalanceDetails id={id} />}
            listState={
                <Results result={result}>
                    {(data) => (
                        <ListEmpty
                            data={data}
                            filtered={!!(q || sign)}
                            title="adminBalances.empty"
                            onFirstPage={() => setPage(0)}
                        />
                    )}
                </Results>
            }
            footer={<Pager page={page} data={result.data} setPage={setPage} setSize={setSize} />}
        />
    );
}
function BalanceDetails({ id }: { id: string }) {
    const { t } = useLanguage();
    const money = useMoney();
    const result = useAdmin<DriverBalance>(`balances/${id}`);
    const [corrects, setCorrects] = useState<Operation>();
    const [revision, setRevision] = useState(0);
    const [notice, setNotice] = useState<{ amount: string; balance: string } | null>(null);
    return (
        <Results result={result}>
            {(balance) => (
                <section className="admin-settings">
                    <article className="sg-card integration-card">
                        <RecordHeading
                            kind="balances"
                            icon="wallet"
                            reference={'ID ' + balance.driver.id}
                            title={
                                <AdminLink to={`/admin.html?tab=users&id=${balance.driver.id}`}>
                                    {balance.driver.name}
                                </AdminLink>
                            }
                        />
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
                        <BalanceForm
                            key={revision + ':' + (corrects?.id || '')}
                            balance={balance}
                            corrects={corrects}
                            onCancelCorrection={() => setCorrects(undefined)}
                            onDone={(operation) => {
                                setNotice({ amount: operation.amount, balance: operation.balanceAfter });
                                setCorrects(undefined);
                                setRevision((n) => n + 1);
                            }}
                        />
                        {notice && (
                            <p className="sg-alert sg-alert--success" role="status">
                                {t('adminBalances.done', {
                                    amount: money(notice.amount),
                                    balance: money(notice.balance),
                                })}
                            </p>
                        )}
                    </article>
                    <Operations
                        driverId={id}
                        onCorrect={(operation) => {
                            setCorrects(operation);
                            requestAnimationFrame(() => document.getElementById('balance-amount')?.focus());
                        }}
                    />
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
    const [, setParams] = useSearchParams();
    const location = useLocation();
    const { params, page, size, setPage, setSize, update, updateMany } = useListParams('op', ['operation']);
    const type = operationTypes.includes(params.get('opType') ?? '') ? params.get('opType')! : '';
    const from = params.get('from') || '';
    const to = params.get('to') || '';
    const selected = params.get('operation');
    const invalidPeriod = !!from && !!to && from > to;
    const result = useAdmin<Page<Operation>>(`balances/${driverId}/operations`, {
        type,
        from,
        to: invalidPeriod ? '' : to,
        page,
        size,
    });
    return (
        <section className="admin-settings-group">
            <h2>{t('balance.history')}</h2>
            <div className="aw-operation-filters">
                <FilterTabs
                    caption
                    label={t('adminBalances.operationType')}
                    value={type}
                    onChange={(v) => update('opType', v)}
                    options={[
                        ['', t('admin.all')],
                        ...operationTypes.map((v) => [v, t('balance.types.' + v)] as const),
                    ]}
                />
                <DateFilter
                    label={t('statistics.period')}
                    start={from}
                    end={to}
                    onChange={(from, to) => updateMany({ from, to })}
                />
            </div>
            <Results result={result}>
                {(data) =>
                    !data.items.length ? (
                        <ListEmpty
                            data={data}
                            filtered={!!type || !!from || !!to}
                            title="balance.empty"
                            onFirstPage={() => setPage(0)}
                        />
                    ) : (
                        <div className="balance-list">
                            {data.items.map((operation) => (
                                <OperationCard
                                    key={operation.id}
                                    operation={operation}
                                    onOpen={() => {
                                        const next = new URLSearchParams(params);
                                        next.set('operation', operation.id);
                                        setParams(next, { replace: true, state: location.state });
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
                setPage={setPage}
                setSize={setSize}
                id="operation-page-size"
            />
            {selected && (
                <OperationDetails
                    driverId={driverId}
                    id={selected}
                    onClose={() => {
                        const next = new URLSearchParams(params);
                        next.delete('operation');
                        setParams(next, { replace: true, state: location.state });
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
                {operation.reason === 'ORDER_COMPLETED'
                    ? t('balance.completed')
                    : operation.reason === 'PROMOTION_PAYMENT'
                      ? t('balance.promotionPayment')
                      : operation.reason === 'DEMO_CARD_TOP_UP'
                        ? t('balance.cardTopUp')
                        : operation.reason}
            </p>
            <p className="sg-hint">
                {t('balance.after')}: <Money value={operation.balanceAfter} />
            </p>
            <ServicePaymentLink operation={operation} admin />
            <div className="balance-links">
                {operation.orderType && operation.orderId && (
                    <AdminLink
                        className="sg-inline-action"
                        to={query('/admin.html', {
                            tab: 'orders',
                            detailType: operation.orderType,
                            id: operation.orderId,
                        })}
                    >
                        {t('balance.order')}
                    </AdminLink>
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
                        <small className="aw-id">ID {operation.id}</small>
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

type BalanceIntent = {
    action: 'top-ups' | 'adjustments';
    amount: string;
    reason: string;
    requestId: string;
    correctsOperationId?: string | null;
};
function readIntent(key: string): BalanceIntent | null {
    try {
        const saved = JSON.parse(sessionStorage.getItem(key) || 'null');
        if (
            saved &&
            ['top-ups', 'adjustments'].includes(saved.action) &&
            typeof saved.amount === 'string' &&
            /^-?\d{1,10}(\.\d{2})?$/.test(saved.amount) &&
            typeof saved.requestId === 'string' &&
            typeof saved.reason === 'string'
        )
            return saved;
    } catch {
        /* The current tab can also keep the intent in memory. */
    }
    return null;
}
function persistIntent(key: string, value: BalanceIntent | null) {
    try {
        if (value) sessionStorage.setItem(key, JSON.stringify(value));
        else sessionStorage.removeItem(key);
    } catch {
        /* Storage is optional. */
    }
}
function BalanceForm({
    balance,
    corrects,
    onCancelCorrection,
    onDone,
}: {
    balance: DriverBalance;
    corrects?: Operation;
    onCancelCorrection: () => void;
    onDone: (operation: Operation) => void;
}) {
    const { t } = useLanguage(),
        client = useQueryClient(),
        { account } = useSession();
    const key = 'sapargo.admin.balance:' + account?.id + ':' + balance.driver.id;
    const [pending, setPending] = useState(() => readIntent(key));
    const suggested = corrects ? -amountCents(corrects.amount) : 0n;
    const [decrease, setDecrease] = useState(pending ? pending.amount.startsWith('-') : suggested < 0n);
    const [adjustment, setAdjustment] = useState(pending?.action === 'adjustments' || !!corrects);
    const [amount, setAmount] = useState(
        pending?.amount.replace(/^-/, '') ||
            (suggested ? fromCents(suggested < 0n ? -suggested : suggested) : ''),
    );
    const [reason, setReason] = useState(pending?.reason || '');
    const [busy, setBusy] = useState(false),
        [error, setError] = useState<unknown>();
    const [errors, setErrors] = useState<Record<string, string>>({});
    const lock = useRef(false);
    const cents = toCents(amount),
        valid = cents !== null && cents > 0n && cents <= MAX_CENTS;
    const signed = cents === null ? 0n : decrease ? -cents : cents;
    const expected = amountCents(balance.amount) + signed;
    const correctionId = pending ? pending.correctsOperationId : corrects?.id;
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current || !valid || !reason.trim()) return;
        lock.current = true;
        setBusy(true);
        setError(undefined);
        setErrors({});
        const intent: BalanceIntent = pending || {
            action: decrease || adjustment || correctionId ? 'adjustments' : 'top-ups',
            amount: fromCents(signed),
            reason: reason.trim(),
            requestId: crypto.randomUUID(),
            correctsOperationId: correctionId,
        };
        persistIntent(key, intent);
        setPending(intent);
        const { action, correctsOperationId, ...data } = intent;
        try {
            const { operation } = await request<{ operation: Operation }>(
                '/api/admin/balances/' + balance.driver.id + '/' + action,
                {
                    method: 'POST',
                    body:
                        action === 'adjustments'
                            ? { ...data, correctsOperationId: correctsOperationId ?? null }
                            : data,
                },
            );
            persistIntent(key, null);
            await Promise.all(
                ['admin', 'balance', 'balance-operations'].map((k) =>
                    client.invalidateQueries({ queryKey: [k] }),
                ),
            );
            onDone(operation);
        } catch (caught) {
            setError(caught);
            if (!keepsRequest(caught)) {
                setPending(null);
                persistIntent(key, null);
            }
            if (caught instanceof ApiError) setErrors(caught.fieldErrors);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <form className="sg-form aw-block" onSubmit={submit}>
            <h3>{t('adminWorkspace.changeBalance')}</h3>
            {correctionId && (
                <p className="sg-hint">
                    {t('adminBalances.correcting')} · {correctionId}
                    {!pending && (
                        <button className="sg-btn sg-btn--outline" type="button" onClick={onCancelCorrection}>
                            {t('common.cancel')}
                        </button>
                    )}
                </p>
            )}
            <div className="aw-segment" role="group" aria-label={t('adminBalances.direction')}>
                {[false, true].map((minus) => (
                    <button
                        key={String(minus)}
                        type="button"
                        className="sg-btn sg-btn--outline"
                        disabled={busy || !!pending}
                        aria-pressed={decrease === minus}
                        onClick={() => setDecrease(minus)}
                    >
                        {minus ? '− ' : '+ '}
                        {t(minus ? 'adminWorkspace.decrease' : 'adminWorkspace.increase')}
                    </button>
                ))}
            </div>
            <Field
                id="balance-amount"
                name="amount"
                label="adminBalances.amount"
                error={errors.amount || (amount && !valid ? 'invalid_money' : undefined)}
            >
                <input
                    id="balance-amount"
                    className="sg-input"
                    required
                    inputMode="decimal"
                    maxLength={13}
                    value={amount}
                    readOnly={!!pending || busy}
                    onChange={(e) => setAmount(e.target.value)}
                />
            </Field>
            <Field id="balance-reason" name="reason" label="adminBalances.basis" error={errors.reason}>
                <textarea
                    id="balance-reason"
                    className="sg-textarea"
                    required
                    maxLength={1000}
                    value={reason}
                    readOnly={!!pending || busy}
                    onChange={(e) => setReason(e.target.value)}
                />
            </Field>
            {!decrease && !correctionId && (
                <label className="sg-check">
                    <input
                        type="checkbox"
                        checked={adjustment}
                        disabled={!!pending || busy}
                        onChange={(e) => setAdjustment(e.target.checked)}
                    />
                    {t('adminWorkspace.bookAdjustment')}
                </label>
            )}
            {valid && (
                <p>
                    {t('adminBalances.expected')} ·{' '}
                    <strong>
                        <Money value={fromCents(expected)} />
                    </strong>
                </p>
            )}
            {valid && expected < 0n && (
                <p className="sg-alert sg-alert--warning">{t('adminBalances.stillNegative')}</p>
            )}
            <FormError error={error} />
            {pending && !busy && <p className="sg-hint">{t('adminBalances.retryHint')}</p>}
            <button
                type="submit"
                className="sg-btn sg-btn--primary"
                disabled={busy || !valid || !reason.trim()}
                aria-busy={busy}
            >
                {t('adminWorkspace.apply')}
            </button>
        </form>
    );
}
