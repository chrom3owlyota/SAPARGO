import { useRef, useState, type FormEvent } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { ApiError, request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { Field, FormError, Modal, Money } from '../components/ui';
import { fromCents, toCents } from '../admin/balanceMoney';
import { CardPaymentFields, validCardFields } from '../promotions/CardPaymentFields';

type TopUpIntent = { amount: string; requestId: string };
type TopUpResult = { id: string; amount: string | number; balanceAfter: string | number };
const MAX_CENTS = 100_000_000_000n;

function stored(key: string): TopUpIntent | null {
    try {
        const value = JSON.parse(sessionStorage.getItem(key) || 'null');
        if (!value || typeof value.amount !== 'string' || typeof value.requestId !== 'string') return null;
        const cents = toCents(value.amount);
        if (
            cents == null ||
            cents <= 0n ||
            cents > MAX_CENTS ||
            !/^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(value.requestId)
        )
            return null;
        return { amount: fromCents(cents), requestId: value.requestId };
    } catch {
        return null;
    }
}

function persist(key: string, value: TopUpIntent | null) {
    try {
        if (value) sessionStorage.setItem(key, JSON.stringify(value));
        else sessionStorage.removeItem(key);
    } catch {
        // The current dialog still retains the request for a safe retry.
    }
}

export function BalanceTopUp({ onClose, onCompleted }: { onClose: () => void; onCompleted: () => void }) {
    const { account } = useSession();
    const { t } = useLanguage();
    const client = useQueryClient();
    const key = `sapargo.balance-top-up.${account?.id}`;
    const [intent, setIntent] = useState<TopUpIntent | null>(() => stored(key));
    const [amount, setAmount] = useState(intent?.amount || '');
    const [fields, setFields] = useState({ name: '', card: '', expiry: '', code: '' });
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const [result, setResult] = useState<TopUpResult>();
    const lock = useRef(false);
    const cents = toCents(amount);
    const validAmount = cents != null && cents > 0n && cents <= MAX_CENTS;

    async function pay(event: FormEvent) {
        event.preventDefault();
        if (lock.current || !account?.roles.includes('DRIVER')) return;
        if (!intent && !validAmount) {
            setError(new ApiError(400, 'balance_top_up_amount_invalid'));
            return;
        }
        if (!intent && !validCardFields(fields)) {
            setError(new ApiError(400, 'promotion_card_invalid'));
            return;
        }
        lock.current = true;
        setBusy(true);
        setError(undefined);
        const next = intent || { amount: fromCents(cents!), requestId: crypto.randomUUID() };
        setIntent(next);
        persist(key, next);
        try {
            const payment = await request<TopUpResult>('/api/balance/top-ups', {
                method: 'POST',
                body: next,
            });
            persist(key, null);
            setIntent(null);
            setFields({ name: '', card: '', expiry: '', code: '' });
            setResult(payment);
            onCompleted();
            void client.invalidateQueries({ queryKey: ['balance', account.id] });
            void client.invalidateQueries({ queryKey: ['balance-operations', account.id] });
            void client.invalidateQueries({ queryKey: ['balance-operation', account.id] });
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
        <Modal title="balance.topUp" dismissible={!busy} onClose={onClose}>
            <div className="promotion-checkout balance-top-up">
                {result ? (
                    <div role="status" className="promotion-payment-success">
                        <div className="promotion-payment-tick" aria-hidden="true">
                            ✓
                        </div>
                        <strong>{t('balance.topUpSuccess')}</strong>
                        <p>
                            {t('balance.topUpAdded')}: <Money value={result.amount} />
                        </p>
                        <p>
                            {t('balance.after')}: <Money value={result.balanceAfter} />
                        </p>
                        <p>
                            {t('balance.topUpOperation')}: {result.id}
                        </p>
                        <button type="button" className="sg-btn sg-btn--primary" onClick={onClose} autoFocus>
                            {t('common.close')}
                        </button>
                    </div>
                ) : (
                    <form onSubmit={pay} noValidate aria-busy={busy}>
                        <Field
                            id="balance-top-up-amount"
                            label="balance.topUpAmount"
                            hint="balance.topUpAmountHint"
                        >
                            <input
                                id="balance-top-up-amount"
                                className="sg-input"
                                type="text"
                                inputMode="decimal"
                                autoComplete="off"
                                placeholder="500"
                                maxLength={13}
                                value={amount}
                                disabled={busy || !!intent}
                                aria-invalid={!!error && !validAmount}
                                onChange={(event) => setAmount(event.target.value)}
                            />
                        </Field>
                        <CardPaymentFields fields={fields} onChange={setFields} disabled={busy || !!intent} />
                        {intent && !busy && <p role="status">{t('balance.topUpRetryHint')}</p>}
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
                                disabled={busy}
                            >
                                {t(
                                    busy
                                        ? 'balance.topUpSending'
                                        : intent
                                          ? 'balance.topUpRetry'
                                          : 'balance.topUpConfirm',
                                )}
                                {validAmount && !busy && (
                                    <>
                                        {' '}
                                        · <Money value={fromCents(cents)} />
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
