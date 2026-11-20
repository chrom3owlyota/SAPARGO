import { useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { ApiError } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { DateTime, Field, FormError, Modal, Money, State } from '../components/ui';
import { useBalance } from '../balance/BalanceNotice';
import { amountCents, fromCents } from '../admin/balanceMoney';
import { listingTypes, usePromotionAction, type Payment, type PaymentIntent, type Promotion } from './api';
import './payment.css';

const demo = { name: 'DEMO USER', card: '4242 4242 4242 4242', expiry: '12/30', code: '123' };
function stored(key: string): PaymentIntent | null {
    try {
        const value = JSON.parse(sessionStorage.getItem(key) || 'null');
        return value &&
            /^[0-9a-f-]{36}$/i.test(value.requestId) &&
            ['DIRECT_DEMO', 'BALANCE'].includes(value.method) &&
            ['SUCCESS', 'FAILED'].includes(value.outcome)
            ? value
            : null;
    } catch {
        return null;
    }
}
function persist(key: string, value: PaymentIntent | null) {
    try {
        if (value) sessionStorage.setItem(key, JSON.stringify(value));
        else sessionStorage.removeItem(key);
    } catch {
        /* The in-memory intent still prevents a changed retry while this dialog is open. */
    }
}
export function PromotionPayment({ item, onClose }: { item: Promotion; onClose: () => void }) {
    const { account } = useSession();
    const { t } = useLanguage();
    const key = `sapargo.promotion-payment.${account?.id}.${item.id}`;
    const [intent, setIntent] = useState<PaymentIntent | null>(() => stored(key));
    const [method, setMethod] = useState<PaymentIntent['method']>(intent?.method || 'DIRECT_DEMO');
    const [outcome, setOutcome] = useState<PaymentIntent['outcome']>(intent?.outcome || 'SUCCESS');
    const [fields, setFields] = useState({ name: '', card: '', expiry: '', code: '' });
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const [paid, setPaid] = useState<Payment>();
    const lock = useRef(false);
    const change = usePromotionAction();
    const balance = useBalance(); // This hook is disabled for every account without the DRIVER role.
    const driver = !!account?.roles.includes('DRIVER');
    const price = amountCents(String(item.price));
    const before = balance.data ? amountCents(String(balance.data.amount)) : null;
    const after = before == null ? null : before - price;
    const missing = after != null && after < 0n ? -after : 0n;
    const type = Object.keys(listingTypes).find((value) => listingTypes[value] === item.listingType);
    const blocked = method === 'BALANCE' && (!driver || before == null || missing > 0n || balance.isError);
    async function pay(event: FormEvent) {
        event.preventDefault();
        if (lock.current || (!intent && blocked)) return;
        if (
            !intent &&
            method === 'DIRECT_DEMO' &&
            Object.keys(demo).some(
                (key) => fields[key as keyof typeof demo].trim() !== demo[key as keyof typeof demo],
            )
        ) {
            setError(new ApiError(400, 'promotion_test_data_required'));
            return;
        }
        lock.current = true;
        setBusy(true);
        setError(undefined);
        const next = intent || {
            requestId: crypto.randomUUID(),
            method,
            outcome: method === 'BALANCE' ? 'SUCCESS' : outcome,
        };
        setIntent(next);
        persist(key, next);
        try {
            const payment = await change<Payment>(`/api/promotions/${item.id}/payments`, next);
            persist(key, null);
            setIntent(null);
            if (payment.outcome === 'SUCCESS') setPaid(payment);
            else setError(new ApiError(402, 'promotion_payment_failed'));
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError && caught.status >= 400 && caught.status < 500) {
                persist(key, null);
                setIntent(null);
            }
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <Modal title="promotion.checkout.title" dismissible={!busy} onClose={onClose}>
            <div className="promotion-checkout">
                <p className="promotion-demo-notice">{t('promotion.checkout.demo')}</p>
                {paid ? (
                    <div role="status" className="promotion-payment-success">
                        <strong>
                            {t('promotion.checkout.activated', {
                                service: t(`promotion.kinds.${item.kind}`),
                            })}
                        </strong>
                        {paid.endsAt && (
                            <p>
                                {t('promotion.checkout.until')} <DateTime value={paid.endsAt} />
                            </p>
                        )}
                        <p>
                            {t('promotion.checkout.paymentId')}: {paid.id}
                        </p>
                        {paid.balanceAfter != null && (
                            <p>
                                {t('balance.after')}: <Money value={paid.balanceAfter} />
                            </p>
                        )}
                        <button type="button" className="sg-btn sg-btn--primary" onClick={onClose}>
                            {t('common.close')}
                        </button>
                    </div>
                ) : (
                    <form onSubmit={pay} noValidate>
                        <dl className="balance-details">
                            <div>
                                <dt>{t('promotion.checkout.service')}</dt>
                                <dd>{t(`promotion.kinds.${item.kind}`)}</dd>
                            </div>
                            <div>
                                <dt>{t('promotion.openListing')}</dt>
                                <dd>
                                    <Link to={`/details.html?type=${type}&id=${item.listingId}`}>
                                        {item.listingId}
                                    </Link>
                                </dd>
                            </div>
                            <div>
                                <dt>{t('promotion.checkout.price')}</dt>
                                <dd>
                                    <Money value={item.price} />
                                </dd>
                            </div>
                            <div>
                                <dt>{t('promotion.checkout.duration')}</dt>
                                <dd>{t('promotion.checkout.hours')}</dd>
                            </div>
                        </dl>
                        <p className="promotion-early-warning" role="note">
                            {t('promotion.checkout.earlyEnd')}
                        </p>
                        <fieldset className="promotion-payment-methods" disabled={busy || !!intent}>
                            <legend>{t('promotion.checkout.method')}</legend>
                            <label>
                                <input
                                    type="radio"
                                    name="promotion-payment-method"
                                    value="DIRECT_DEMO"
                                    checked={method === 'DIRECT_DEMO'}
                                    onChange={() => setMethod('DIRECT_DEMO')}
                                />
                                {t('promotion.checkout.direct')}
                            </label>
                            <label>
                                <input
                                    type="radio"
                                    name="promotion-payment-method"
                                    value="BALANCE"
                                    checked={method === 'BALANCE'}
                                    disabled={!driver}
                                    onChange={() => setMethod('BALANCE')}
                                />
                                {t('promotion.checkout.balance')}
                            </label>
                            {!driver && <p className="sg-hint">{t('promotion.checkout.driverOnly')}</p>}
                        </fieldset>
                        {method === 'DIRECT_DEMO' ? (
                            <div className="promotion-test-card">
                                <p className="sg-hint">{t('promotion.checkout.testOnly')}</p>
                                <button
                                    type="button"
                                    className="sg-btn sg-btn--outline"
                                    disabled={busy || !!intent}
                                    onClick={() => setFields({ ...demo })}
                                >
                                    {t('promotion.checkout.fill')}
                                </button>
                                {(['name', 'card', 'expiry', 'code'] as const).map((name) => (
                                    <Field
                                        key={name}
                                        id={`demo-${name}`}
                                        label={`promotion.checkout.${name}`}
                                    >
                                        <input
                                            id={`demo-${name}`}
                                            className="sg-input"
                                            type="text"
                                            inputMode={name === 'name' ? 'text' : 'numeric'}
                                            autoComplete="off"
                                            maxLength={name === 'name' ? 40 : name === 'card' ? 19 : 5}
                                            value={fields[name]}
                                            disabled={busy || !!intent}
                                            onChange={(event) =>
                                                setFields({ ...fields, [name]: event.target.value })
                                            }
                                        />
                                    </Field>
                                ))}
                                <Field id="demo-outcome" label="promotion.checkout.result">
                                    <select
                                        id="demo-outcome"
                                        className="sg-select"
                                        disabled={busy || !!intent}
                                        value={outcome}
                                        onChange={(event) =>
                                            setOutcome(event.target.value as PaymentIntent['outcome'])
                                        }
                                    >
                                        <option value="SUCCESS">{t('promotion.checkout.success')}</option>
                                        <option value="FAILED">{t('promotion.checkout.failure')}</option>
                                    </select>
                                </Field>
                            </div>
                        ) : (
                            <div className="promotion-balance-preview">
                                {balance.isPending ? (
                                    <State />
                                ) : balance.isError ? (
                                    <State state="error" retry={() => void balance.refetch()} />
                                ) : (
                                    <>
                                        <p>
                                            {t('balance.current')}: <Money value={balance.data?.amount} />
                                        </p>
                                        <p>
                                            {t('promotion.checkout.price')}: <Money value={item.price} />
                                        </p>
                                        <p>
                                            {t('promotion.checkout.after')}:{' '}
                                            <Money value={after == null ? null : fromCents(after)} />
                                        </p>
                                        {missing > 0n && (
                                            <div role="status">
                                                <p>
                                                    {t('promotion.checkout.missing')}:{' '}
                                                    <Money value={fromCents(missing)} />
                                                </p>
                                                <p>{t('promotion.checkout.topUpHint')}</p>
                                                <button
                                                    type="button"
                                                    className="sg-btn sg-btn--outline"
                                                    disabled={busy || !!intent}
                                                    onClick={() => setMethod('DIRECT_DEMO')}
                                                >
                                                    {t('promotion.checkout.chooseDirect')}
                                                </button>
                                                <Link to="/balance.html">{t('balance.title')}</Link>
                                            </div>
                                        )}
                                    </>
                                )}
                            </div>
                        )}
                        {intent && !busy && <p role="status">{t('promotion.checkout.retryHint')}</p>}
                        <FormError error={error} />
                        <div className="promo-actions">
                            <button
                                type="button"
                                className="sg-btn sg-btn--outline"
                                disabled={busy}
                                onClick={onClose}
                            >
                                {t('common.cancel')}
                            </button>
                            <button
                                type="submit"
                                className="sg-btn sg-btn--primary"
                                disabled={busy || (!intent && blocked)}
                            >
                                {t(
                                    busy
                                        ? 'promotion.checkout.sending'
                                        : intent
                                          ? 'promotion.checkout.retry'
                                          : 'promotion.checkout.confirm',
                                )}
                            </button>
                        </div>
                    </form>
                )}
            </div>
        </Modal>
    );
}
