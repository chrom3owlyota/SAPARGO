import { useRef, useState, type FormEvent } from 'react';
import { PublicId } from '../components/PublicId';
import { ApiError } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { DateTime, Field, FormError, Modal, Money, State } from '../components/ui';
import { useBalance } from '../balance/BalanceNotice';
import { amountCents, fromCents } from '../admin/balanceMoney';
import {
    listingTypes,
    usePromotionAction,
    type Payment,
    type PaymentIntent,
    type BatchPaymentIntent,
    type Promotion,
} from './api';
import { DemoCardPreview, formatDemoCard, formatDemoExpiry } from './DemoCardPreview';
import './payment.css';

type CardFields = { name: string; card: string; expiry: string; code: string };
function validCardFields(fields: CardFields) {
    const expiry = /^(0[1-9]|1[0-2])\/(\d{2})$/.exec(fields.expiry);
    const now = new Date();
    return (
        fields.name.trim().length > 0 &&
        /^\d{16}$/.test(fields.card.replace(/\s/g, '')) &&
        /^\d{3}$/.test(fields.code) &&
        !!expiry &&
        (2000 + Number(expiry[2])) * 12 + Number(expiry[1]) >= now.getFullYear() * 12 + now.getMonth() + 1
    );
}
type CheckoutIntent = PaymentIntent | BatchPaymentIntent;
function stored(key: string, ids: string[]): CheckoutIntent | null {
    try {
        const value = JSON.parse(sessionStorage.getItem(key) || 'null');
        const uuid = (input: unknown) => typeof input === 'string' && /^[0-9a-f-]{36}$/i.test(input);
        if (
            !value ||
            !['DIRECT_DEMO', 'BALANCE'].includes(value.method) ||
            !['SUCCESS', 'FAILED'].includes(value.outcome)
        )
            return null;
        if (ids.length === 1 && uuid(value.requestId))
            return { requestId: value.requestId, method: value.method, outcome: value.outcome };
        if (
            ids.length > 1 &&
            Array.isArray(value.items) &&
            value.items.length === ids.length &&
            value.items.every(
                (item: { promotionId?: string; requestId?: string }) =>
                    item && typeof item.promotionId === 'string' && uuid(item.requestId),
            ) &&
            value.items
                .map((item: { promotionId: string }) => item.promotionId)
                .sort()
                .join('.') === ids.join('.') &&
            new Set(value.items.map((item: { requestId: string }) => item.requestId)).size === ids.length
        )
            return {
                items: value.items.map((item: { promotionId: string; requestId: string }) => ({
                    promotionId: item.promotionId,
                    requestId: item.requestId,
                })),
                method: value.method,
                outcome: value.outcome,
            };
        return null;
    } catch {
        return null;
    }
}
function persist(key: string, value: CheckoutIntent | null) {
    try {
        if (value) sessionStorage.setItem(key, JSON.stringify(value));
        else sessionStorage.removeItem(key);
    } catch {
        /* The in-memory intent still prevents a changed retry while this dialog is open. */
    }
}
type CheckoutProps = { onClose: () => void } & (
    { item: Promotion; items?: never } | { items: Promotion[]; item?: never }
);

export function PromotionPayment({ item: single, items, onClose }: CheckoutProps) {
    const purchases = items ?? (single ? [single] : []);
    const item = purchases[0];
    const ids = purchases.map((value) => value.id).sort();
    const { account } = useSession();
    const { t } = useLanguage();
    const key = `sapargo.promotion-payment.${account?.id}.${ids.join('.')}`;
    const [intent, setIntent] = useState<CheckoutIntent | null>(() => stored(key, ids));
    const [method, setMethod] = useState<PaymentIntent['method']>(intent?.method || 'DIRECT_DEMO');
    const [fields, setFields] = useState({ name: '', card: '', expiry: '', code: '' });
    const [flipped, setFlipped] = useState(false);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const [paid, setPaid] = useState<Payment[]>();
    const lock = useRef(false);
    const change = usePromotionAction();
    const balance = useBalance(); // This hook is disabled for every account without the DRIVER role.
    const driver = !!account?.roles.includes('DRIVER');
    const price = purchases.reduce((total, value) => total + amountCents(String(value.price)), 0n);
    const before = balance.data ? amountCents(String(balance.data.amount)) : null;
    const after = before == null ? null : before - price;
    const missing = after != null && after < 0n ? -after : 0n;
    const type = Object.keys(listingTypes).find((value) => listingTypes[value] === item.listingType);
    const blocked = method === 'BALANCE' && (!driver || before == null || missing > 0n || balance.isError);
    async function pay(event: FormEvent) {
        event.preventDefault();
        if (lock.current || (!intent && blocked)) return;
        if (!intent && method === 'DIRECT_DEMO' && !validCardFields(fields)) {
            setError(new ApiError(400, 'promotion_card_invalid'));
            return;
        }
        lock.current = true;
        setBusy(true);
        setError(undefined);
        const next: CheckoutIntent = intent || {
            ...(purchases.length > 1
                ? {
                      items: purchases.map((value) => ({
                          promotionId: value.id,
                          requestId: crypto.randomUUID(),
                      })),
                  }
                : { requestId: crypto.randomUUID() }),
            method,
            outcome: 'SUCCESS',
        };
        setIntent(next);
        persist(key, next);
        try {
            const result = await change<Payment | Payment[]>(
                purchases.length > 1 ? '/api/promotions/payments' : `/api/promotions/${item.id}/payments`,
                next,
            );
            const payment = Array.isArray(result) ? result : [result];
            persist(key, null);
            setIntent(null);
            if (payment.every((value) => value.outcome === 'SUCCESS')) setPaid(payment);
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
                {paid ? (
                    <div role="status" className="promotion-payment-success">
                        <div className="promotion-payment-tick" aria-hidden="true">
                            ✓
                        </div>
                        <strong>
                            {purchases.length > 1
                                ? t('promotion.checkout.activatedMany')
                                : t('promotion.checkout.activated', {
                                      service: t(`promotion.kinds.${item.kind}`),
                                  })}
                        </strong>
                        <ul className="promotion-activated-list">
                            {paid.map((payment) => (
                                <li key={payment.id}>
                                    <span>
                                        {t(
                                            `promotion.kinds.${purchases.find((value) => value.id === payment.promotionId)?.kind ?? item.kind}`,
                                        )}
                                    </span>
                                    {payment.endsAt && (
                                        <span>
                                            {t('promotion.checkout.until')}{' '}
                                            <DateTime value={payment.endsAt} />
                                        </span>
                                    )}
                                </li>
                            ))}
                        </ul>
                        <p>
                            {t('promotion.checkout.paymentId')}: {paid[0].id}
                        </p>
                        {paid.at(-1)?.balanceAfter != null && (
                            <p>
                                {t('balance.after')}: <Money value={paid.at(-1)!.balanceAfter} />
                            </p>
                        )}
                        <button type="button" className="sg-btn sg-btn--primary" onClick={onClose} autoFocus>
                            {t('common.close')}
                        </button>
                    </div>
                ) : (
                    <form onSubmit={pay} noValidate aria-busy={busy}>
                        <dl className="balance-details">
                            <div>
                                <dt>
                                    {t(
                                        purchases.length > 1
                                            ? 'promotion.checkout.services'
                                            : 'promotion.checkout.service',
                                    )}
                                </dt>
                                <dd>
                                    {purchases.length > 1 ? (
                                        <ul className="promotion-checkout-services">
                                            {purchases.map((value) => (
                                                <li key={value.id}>
                                                    <span>{t(`promotion.kinds.${value.kind}`)}</span>
                                                    <Money value={value.price} />
                                                </li>
                                            ))}
                                        </ul>
                                    ) : (
                                        t(`promotion.kinds.${item.kind}`)
                                    )}
                                </dd>
                            </div>
                            <div>
                                <dt>{t('promotion.openListing')}</dt>
                                <dd>
                                    <PublicId
                                        value={item.listingId}
                                        displayValue={item.listingId.slice(0, 5)}
                                        copyValue={item.listingId}
                                        href={`/details.html?type=${type}&id=${item.listingId}`}
                                    />
                                </dd>
                            </div>
                            <div>
                                <dt>{t('promotion.checkout.price')}</dt>
                                <dd>
                                    <Money value={fromCents(price)} />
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
                                <span>{t('promotion.checkout.direct')}</span>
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
                                <span>
                                    {t('promotion.checkout.balance')}
                                    {!driver && (
                                        <span className="sg-hint">{t('promotion.checkout.driverOnly')}</span>
                                    )}
                                </span>
                            </label>
                        </fieldset>
                        {method === 'DIRECT_DEMO' ? (
                            <div className="promotion-test-card">
                                <DemoCardPreview fields={fields} flipped={flipped} />
                                <Field id="demo-card" label="promotion.checkout.card">
                                    <input
                                        id="demo-card"
                                        className="sg-input"
                                        type="text"
                                        inputMode="numeric"
                                        autoComplete="off"
                                        placeholder="0000 0000 0000 0000"
                                        maxLength={19}
                                        value={fields.card}
                                        disabled={busy || !!intent}
                                        onChange={(event) =>
                                            setFields({ ...fields, card: formatDemoCard(event.target.value) })
                                        }
                                    />
                                </Field>
                                <Field id="demo-name" label="promotion.checkout.name">
                                    <input
                                        id="demo-name"
                                        className="sg-input promotion-cardholder-input"
                                        type="text"
                                        autoComplete="off"
                                        placeholder={t('promotion.checkout.namePlaceholder')}
                                        maxLength={40}
                                        value={fields.name}
                                        disabled={busy || !!intent}
                                        onChange={(event) =>
                                            setFields({ ...fields, name: event.target.value.toUpperCase() })
                                        }
                                    />
                                </Field>
                                <div className="promotion-card-fields">
                                    <Field id="demo-expiry" label="promotion.checkout.expiry">
                                        <input
                                            id="demo-expiry"
                                            className="sg-input"
                                            type="text"
                                            inputMode="numeric"
                                            autoComplete="off"
                                            placeholder={t('promotion.checkout.expiryPlaceholder')}
                                            maxLength={5}
                                            value={fields.expiry}
                                            disabled={busy || !!intent}
                                            onChange={(event) =>
                                                setFields({
                                                    ...fields,
                                                    expiry: formatDemoExpiry(event.target.value),
                                                })
                                            }
                                        />
                                    </Field>
                                    <Field id="demo-code" label="promotion.checkout.code">
                                        <input
                                            id="demo-code"
                                            className="sg-input"
                                            type="password"
                                            inputMode="numeric"
                                            autoComplete="off"
                                            placeholder="•••"
                                            maxLength={3}
                                            value={fields.code}
                                            disabled={busy || !!intent}
                                            onChange={(event) =>
                                                setFields({
                                                    ...fields,
                                                    code: event.target.value.replace(/\D/g, '').slice(0, 3),
                                                })
                                            }
                                            onFocus={() => setFlipped(true)}
                                            onBlur={() => setFlipped(false)}
                                        />
                                    </Field>
                                </div>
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
                                            {t('promotion.checkout.price')}:{' '}
                                            <Money value={fromCents(price)} />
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
                                aria-busy={busy}
                                disabled={busy || (!intent && blocked)}
                            >
                                {t(
                                    busy
                                        ? 'promotion.checkout.sending'
                                        : intent
                                          ? 'promotion.checkout.retry'
                                          : 'promotion.checkout.confirm',
                                )}
                                {!busy && !intent && (
                                    <>
                                        {' '}
                                        · <Money value={fromCents(price)} />
                                    </>
                                )}
                            </button>
                        </div>
                    </form>
                )}
            </div>
        </Modal>
    );
}
