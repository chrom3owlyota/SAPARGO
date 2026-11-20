import { useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { Action, DateTime, Field, FormError, Modal, Money, State } from '../components/ui';
import { ListEmpty, Pager, useAdmin, useAdminNotice, useListParams } from '../admin/common';
import { FilterTabs, RecordWorkspace } from '../admin/Workspace';
import { PromotionPayment } from './PromotionPayment';
import { query } from '../api';
import type { Page } from '../types';
import {
    listingTypes,
    nextExpiry,
    usePromotionAction,
    useTariffs,
    type OwnerView,
    type Promotion,
    type Tariff,
    type Payment,
} from './api';

export function PromotionRow({
    item,
    admin = false,
    available = true,
}: {
    item: Promotion;
    admin?: boolean;
    available?: boolean;
}) {
    const { t } = useLanguage();
    const [checkout, setCheckout] = useState(false);
    const [disabling, setDisabling] = useState(false);
    const [history, setHistory] = useState(false);
    const type = Object.keys(listingTypes).find((key) => listingTypes[key] === item.listingType);
    const canDisable = ['AWAITING_PAYMENT', 'ACTIVE'].includes(item.status);
    return (
        <article className="promo-row" id={`promotion-${item.id}`}>
            <div className="promo-summary">
                <strong>
                    {t('promotion.kinds.' + item.kind)} · <Money value={item.price} />
                </strong>
                <span className="sg-chip">{t('promotion.status.' + item.status)}</span>
            </div>
            {admin && (
                <p>
                    <Link to={`/user.html?id=${item.ownerId}`}>{item.ownerName}</Link> ·{' '}
                    <Link to={'/details.html?type=' + type + '&id=' + item.listingId}>
                        {t('promotion.openListing')}
                    </Link>
                </p>
            )}
            <p className="sg-muted">
                {t('promotion.created')} <DateTime value={item.createdAt} />
            </p>
            {item.demoPaidAt && (
                <p>
                    {t('promotion.paid')} <DateTime value={item.demoPaidAt} />
                </p>
            )}
            {item.startsAt && item.endsAt && (
                <p>
                    {t('promotion.period')} <DateTime value={item.startsAt} /> -{' '}
                    <DateTime value={item.endsAt} /> ·{' '}
                    {item.activationSource === 'SYSTEM' ? t('promotion.checkout.system') : item.activatedBy}
                </p>
            )}
            {item.terminatedAt && (
                <p>
                    {t('promotion.stopped')} <DateTime value={item.terminatedAt} /> ·{' '}
                    {item.disabledBy || t('promotion.checkout.system')}
                    {item.terminationReason && (
                        <span>
                            {' '}
                            ·{' '}
                            {[
                                'TIME_EXPIRED',
                                'LISTING_EXPIRED',
                                'LISTING_CLOSED',
                                'ADMIN_REMOVED',
                                'LEGACY_DISABLED',
                                'LEGACY_UNAVAILABLE',
                            ].includes(item.terminationReason)
                                ? t(`promotion.termination.${item.terminationReason}`)
                                : item.terminationReason}
                        </span>
                    )}
                </p>
            )}
            {item.paymentId && (
                <div className="promo-payment-id" id={`payment-${item.paymentId}`}>
                    <p>
                        <button type="button" className="sg-inline-action" onClick={() => setHistory(true)}>
                            {t('promotion.checkout.paymentId')}: {item.paymentId}
                        </button>{' '}
                        · {t(`promotion.paymentMethods.${item.paymentMethod}`)}
                    </p>
                    {item.balanceOperationId && (
                        <Link
                            to={
                                admin
                                    ? `/admin.html?tab=balances&id=${item.ownerId}&operation=${item.balanceOperationId}`
                                    : `/balance.html?id=${item.balanceOperationId}`
                            }
                        >
                            {t('balance.operation')}
                        </Link>
                    )}
                </div>
            )}
            <details open={history} onToggle={(event) => setHistory(event.currentTarget.open)}>
                <summary>{t('promotion.checkout.paymentHistory')}</summary>
                {history && <PaymentHistory id={item.id} admin={admin} />}
            </details>
            <div className="promo-actions">
                {!admin && available && item.status === 'AWAITING_PAYMENT' && (
                    <button
                        type="button"
                        className="sg-btn sg-btn--outline"
                        onClick={() => setCheckout(true)}
                    >
                        {t('promotion.pay')}
                    </button>
                )}
                {admin && canDisable && (
                    <button
                        type="button"
                        className="sg-btn sg-btn--outline"
                        onClick={() => setDisabling(true)}
                    >
                        {t('promotion.disable')}
                    </button>
                )}
                {checkout && <PromotionPayment item={item} onClose={() => setCheckout(false)} />}
                {disabling && <DisablePromotion item={item} onClose={() => setDisabling(false)} />}
            </div>
        </article>
    );
}

function PaymentHistory({ id, admin }: { id: string; admin: boolean }) {
    const { t } = useLanguage();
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
        <div>
            {!result.data.items.length && <p>{t('promotion.checkout.noPayments')}</p>}
            {result.data.items.map((payment) => (
                <article className="promo-payment-id" key={payment.id}>
                    <p>
                        {t(`promotion.checkout.${payment.outcome === 'SUCCESS' ? 'success' : 'failure'}`)} ·{' '}
                        <Money value={payment.amount} /> · {t(`promotion.paymentMethods.${payment.method}`)}
                    </p>
                    <p>
                        ID {payment.id} · <DateTime value={payment.createdAt} />
                    </p>
                    {payment.failureCode && <p>{t(`errors.${payment.failureCode}`)}</p>}
                    {payment.legacy && <p>{t('promotion.checkout.legacy')}</p>}
                    <p className="sg-hint">{t('promotion.checkout.demo')}</p>
                </article>
            ))}
            <Pager page={page} data={result.data} setPage={setPage} />
        </div>
    );
}
function DisablePromotion({ item, onClose }: { item: Promotion; onClose: () => void }) {
    const { t } = useLanguage();
    const change = usePromotionAction();
    const notice = useAdminNotice();
    const [reason, setReason] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const lock = useRef(false);
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current || !reason.trim()) return;
        lock.current = true;
        setBusy(true);
        setError(undefined);
        try {
            await change(`/api/admin/promotions/${item.id}/disable`, { reason: reason.trim() });
            notice();
            onClose();
        } catch (caught) {
            setError(caught);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <Modal title="promotion.disable" onClose={onClose} dismissible={!busy}>
            <form onSubmit={submit}>
                <Field id="promotion-disable-reason" label="promotion.checkout.disableReason">
                    <textarea
                        id="promotion-disable-reason"
                        className="sg-textarea"
                        maxLength={1000}
                        required
                        value={reason}
                        disabled={busy}
                        onChange={(event) => setReason(event.target.value)}
                    />
                </Field>
                <FormError error={error} />
                <button className="sg-btn sg-btn--primary" disabled={busy || !reason.trim()}>
                    {t('promotion.disable')}
                </button>
            </form>
        </Modal>
    );
}

function AdminPromotionDetails({ id }: { id: string }) {
    const result = useAdmin<Promotion>(`promotions/${id}`);
    if (result.isPending) return <State />;
    if (result.isError) return <State state="error" retry={() => void result.refetch()} />;
    return <PromotionRow item={result.data} admin />;
}

function nextActiveExpiry(requests: Promotion[] = []) {
    return nextExpiry(
        requests.flatMap((item) => (item.status === 'ACTIVE' && item.endsAt ? [item.endsAt] : [])),
    );
}

export function OwnerPromotions({ type, id }: { type: string; id: string }) {
    const { t } = useLanguage();
    const { account } = useSession();
    const tariffs = useTariffs();
    const change = usePromotionAction();
    const path = '/api/promotions/listings/' + listingTypes[type] + '/' + id;
    const mine = useQuery({
        queryKey: ['promotions', 'owner', account?.id, type, id],
        queryFn: ({ signal }) => request<OwnerView>(path, { signal }),
        refetchInterval: ({ state }) => nextActiveExpiry(state.data?.requests),
    });
    if (mine.isError || tariffs.isError)
        return (
            <State
                state="error"
                retry={() => {
                    void mine.refetch();
                    void tariffs.refetch();
                }}
            />
        );
    if (!mine.data || !tariffs.data) return <State />;
    const { available, requests } = mine.data;
    if (!available && !requests.length) return null;
    return (
        <section className="sg-card promo-panel">
            <h2>{t('promotion.title')}</h2>
            {available ? (
                <>
                    <p className="sg-muted">{t('promotion.how')}</p>
                    {tariffs.data.map((tariff) => (
                        <div className="promo-option" key={tariff.kind}>
                            <div>
                                <strong>
                                    {t('promotion.kinds.' + tariff.kind)} · <Money value={tariff.price} />
                                </strong>
                                <p className="sg-muted">{t('promotion.hints.' + tariff.kind)}</p>
                            </div>
                            {!requests.some(
                                (item) =>
                                    item.kind === tariff.kind &&
                                    item.status !== 'EXPIRED' &&
                                    item.status !== 'DISABLED',
                            ) && (
                                <Action
                                    label="promotion.choose"
                                    action={() =>
                                        change(path, { kind: tariff.kind, expectedPrice: tariff.price })
                                    }
                                />
                            )}
                        </div>
                    ))}
                </>
            ) : (
                <p>{t('promotion.unavailable')}</p>
            )}
            {requests.length > 0 && (
                <>
                    <h3>{t('promotion.history')}</h3>
                    {requests.map((item) => (
                        <PromotionRow key={item.id} item={item} available={available} />
                    ))}
                </>
            )}
        </section>
    );
}

function TariffField({ tariff }: { tariff: Tariff }) {
    const { t } = useLanguage();
    const [draft, setDraft] = useState(String(tariff.price));
    const [error, setError] = useState<unknown>();
    const [saving, setSaving] = useState(false);
    const lock = useRef(false);
    const change = usePromotionAction();
    const notice = useAdminNotice();
    async function save(event: FormEvent) {
        event.preventDefault();
        if (lock.current) return;
        lock.current = true;
        setSaving(true);
        setError(undefined);
        try {
            await change('/api/admin/promotions/tariffs/' + tariff.kind, { price: Number(draft) }, 'PUT');
            notice();
        } catch (caught) {
            setError(caught);
        } finally {
            lock.current = false;
            setSaving(false);
        }
    }
    return (
        <form className="promo-option" onSubmit={save}>
            <label htmlFor={'price-' + tariff.kind}>{t('promotion.kinds.' + tariff.kind)}</label>
            <div className="promo-actions">
                <input
                    className="sg-input"
                    id={'price-' + tariff.kind}
                    type="number"
                    min="0.01"
                    max="99999999.99"
                    step="0.01"
                    required
                    value={draft}
                    onChange={(event) => setDraft(event.target.value)}
                />
                <button
                    className="sg-btn sg-btn--outline"
                    disabled={saving || Number(draft) === tariff.price}
                >
                    {t('promotion.save')}
                </button>
            </div>
            <FormError error={error} />
        </form>
    );
}

export function AdminPromotions() {
    const { t } = useLanguage();
    const { params, update, page, size, setPage, setSize } = useListParams('', ['id']);
    const tariffs = useTariffs();
    const kind = params.get('kind') || '',
        status = params.get('status') || '';
    const list = useAdmin<Page<Promotion>>('promotions', { page, size, kind, status }, (data) =>
        nextActiveExpiry(data.items),
    );
    const view = params.get('view') || '';
    const items: (Promotion | Tariff)[] = [
        ...(view === 'requests' ? [] : tariffs.data || []),
        ...(view === 'tariffs' ? [] : list.data?.items || []),
    ];
    return (
        <RecordWorkspace
            tab="promotions"
            items={items}
            filters={
                <>
                    <FilterTabs
                        label={t('admin.tabs.promotions')}
                        value={view}
                        onChange={(v) => update('view', v)}
                        options={[
                            ['', t('admin.all')],
                            ['tariffs', t('promotion.tariffs')],
                            ['requests', t('promotion.requests')],
                        ]}
                    />
                    {view !== 'tariffs' && (
                        <>
                            <Field id="promotion-filter-kind" label="promotion.checkout.service">
                                <select
                                    id="promotion-filter-kind"
                                    className="sg-select"
                                    value={kind}
                                    onChange={(event) => update('kind', event.target.value)}
                                >
                                    <option value="">{t('admin.all')}</option>
                                    {['BOOST', 'HIGHLIGHT', 'URGENT'].map((value) => (
                                        <option key={value} value={value}>
                                            {t(`promotion.kinds.${value}`)}
                                        </option>
                                    ))}
                                </select>
                            </Field>
                            <Field id="promotion-filter-status" label="promotion.checkout.state">
                                <select
                                    id="promotion-filter-status"
                                    className="sg-select"
                                    value={status}
                                    onChange={(event) => update('status', event.target.value)}
                                >
                                    <option value="">{t('admin.all')}</option>
                                    {['AWAITING_PAYMENT', 'ACTIVE', 'EXPIRED', 'DISABLED'].map((value) => (
                                        <option key={value} value={value}>
                                            {t(`promotion.status.${value}`)}
                                        </option>
                                    ))}
                                </select>
                            </Field>
                        </>
                    )}
                    {view !== 'requests' && tariffs.isError && (
                        <State state="error" retry={() => void tariffs.refetch()} />
                    )}
                    {view !== 'tariffs' && list.isError && (
                        <State state="error" retry={() => void list.refetch()} />
                    )}
                </>
            }
            row={(item) =>
                'id' in item
                    ? {
                          id: item.id,
                          title: t('promotion.kinds.' + item.kind),
                          meta: item.ownerName,
                          value: t('promotion.status.' + item.status),
                          icon: 'promo',
                      }
                    : {
                          id: item.kind,
                          title: t('promotion.kinds.' + item.kind),
                          meta: t('promotion.tariffs'),
                          value: <Money value={item.price} />,
                          icon: 'promo',
                      }
            }
            listState={
                (view !== 'tariffs' && list.isPending) || (view !== 'requests' && tariffs.isPending) ? (
                    <State />
                ) : list.data && view !== 'tariffs' ? (
                    <ListEmpty
                        data={list.data}
                        filtered={!!kind || !!status}
                        onFirstPage={() => setPage(0)}
                    />
                ) : (
                    <State state="empty" />
                )
            }
            detail={(id, item) =>
                item ? (
                    'id' in item ? (
                        <PromotionRow item={item} admin />
                    ) : (
                        <TariffField key={item.kind + ':' + item.price} tariff={item} />
                    )
                ) : /^[0-9a-f-]{36}$/i.test(id) ? (
                    <AdminPromotionDetails id={id} />
                ) : (
                    <p>{t('adminWorkspace.absent')}</p>
                )
            }
            footer={
                view !== 'tariffs' && (
                    <Pager page={page} data={list.data} setPage={setPage} setSize={setSize} />
                )
            }
        />
    );
}
