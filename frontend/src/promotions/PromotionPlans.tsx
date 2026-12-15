import { useId, useRef, useState } from 'react';
import { locales, useLanguage } from '../i18n';
import { DateTime, FormError, Money } from '../components/ui';
import { amountCents, fromCents } from '../admin/balanceMoney';
import { PromotionHistory } from './PromotionHistory';
import { listingTypes, usePromotionAction, type Kind, type Promotion, type Tariff } from './api';
import { PromotionPayment } from './PromotionPayment';
import './plans.css';

function ServiceSymbol({ kind }: { kind: Kind }) {
    return (
        <span className="promo-service-icon" aria-hidden="true">
            <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.8"
                strokeLinecap="round"
                strokeLinejoin="round"
            >
                {kind === 'BOOST' ? (
                    <path d="M12 20V4m-7 7 7-7 7 7" />
                ) : kind === 'HIGHLIGHT' ? (
                    <>
                        <rect x="5" y="4" width="14" height="16" rx="4" />
                        <path d="M9 12h6" />
                    </>
                ) : (
                    <path d="m13 3-9 11h7l-1 7 10-12h-7l1-6Z" />
                )}
            </svg>
        </span>
    );
}

export function PromotionPlans({
    type,
    id,
    listingPublicId,
    available,
    requests,
    tariffs,
}: {
    type: string;
    id: string;
    listingPublicId: string;
    available: boolean;
    requests: Promotion[];
    tariffs: Tariff[];
}) {
    const { t, language } = useLanguage();
    const uid = useId();
    const [selection, setSelection] = useState<Kind[] | null>(null);
    const [checkout, setCheckout] = useState<Promotion[]>();
    const [history, setHistory] = useState(false);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<unknown>();
    const lock = useRef(false);
    const change = usePromotionAction();
    const options = (['BOOST', 'HIGHLIGHT', 'URGENT'] as const).flatMap((kind) => {
        const tariff = tariffs.find((value) => value.kind === kind);
        return tariff
            ? [
                  {
                      tariff,
                      active: requests.find((value) => value.kind === kind && value.status === 'ACTIVE'),
                      pending: requests.find(
                          (value) => value.kind === kind && value.status === 'AWAITING_PAYMENT',
                      ),
                  },
              ]
            : [];
    });
    const pending = requests.filter((value) => value.status === 'AWAITING_PAYMENT');
    const selectedKinds = selection ?? pending.slice(0, 1).map((value) => value.kind);
    const selected = options.filter((value) => selectedKinds.includes(value.tariff.kind) && !value.active);
    const totalCents = selected.reduce(
        (sum, value) => sum + amountCents(String(value.pending?.price ?? value.tariff.price)),
        0n,
    );
    const total = fromCents(totalCents);
    const totalLabel = t('money.amount', {
        amount: new Intl.NumberFormat(locales[language], { maximumFractionDigits: 2 }).format(Number(total)),
    });
    async function openPayment() {
        if (lock.current || !available || !selected.length) return;
        lock.current = true;
        setBusy(true);
        setError(undefined);
        try {
            const purchases: Promotion[] = [];
            for (const option of selected) {
                purchases.push(
                    option.pending ??
                        (await change<Promotion>(`/api/promotions/listings/${listingTypes[type]}/${id}`, {
                            kind: option.tariff.kind,
                            expectedPrice: option.tariff.price,
                        })),
                );
            }
            setCheckout(purchases);
        } catch (caught) {
            setError(caught);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <section className="sg-card promo-panel promo-plans" aria-labelledby={`${uid}-title`}>
            <header className="promo-plans-heading">
                <h2 id={`${uid}-title`}>{t('promotion.title')}</h2>
                <p>{t('promotion.how')}</p>
            </header>
            {!available && <p>{t('promotion.unavailable')}</p>}
            <div className="promo-services" role="list">
                {options.map(({ tariff, active, pending: unpaid }) => (
                    <article
                        role="listitem"
                        className={`promo-service-card${selected.some((value) => value.tariff.kind === tariff.kind) ? ' is-selected' : ''}`}
                        key={tariff.kind}
                        data-kind={tariff.kind}
                    >
                        <ServiceSymbol kind={tariff.kind} />
                        <h3>{t(`promotion.kinds.${tariff.kind}`)}</h3>
                        <p className="promo-service-hint">{t(`promotion.hints.${tariff.kind}`)}</p>
                        <p className="promo-service-price">
                            <Money value={active?.price ?? unpaid?.price ?? tariff.price} />
                        </p>
                        {active ? (
                            <div className="promo-service-active">
                                <span className="promo-service-status" role="status">
                                    {t('promotion.status.ACTIVE')}
                                </span>
                                {active.endsAt && (
                                    <span className="promo-service-until">
                                        {language !== 'ky' && <>{t('promotion.until')} </>}
                                        <DateTime value={active.endsAt} />
                                        {language === 'ky' && <> {t('promotion.until')}</>}
                                    </span>
                                )}
                            </div>
                        ) : (
                            <button
                                type="button"
                                className="sg-btn promo-warm-button promo-service-select"
                                disabled={!available || busy}
                                aria-pressed={selected.some((value) => value.tariff.kind === tariff.kind)}
                                aria-label={t('promotion.selectService', {
                                    service: t(`promotion.kinds.${tariff.kind}`),
                                })}
                                onClick={() => {
                                    setSelection(
                                        selectedKinds.includes(tariff.kind)
                                            ? selectedKinds.filter((value) => value !== tariff.kind)
                                            : [...selectedKinds, tariff.kind],
                                    );
                                    setError(undefined);
                                }}
                            >
                                {t(
                                    selectedKinds.includes(tariff.kind)
                                        ? 'promotion.selected'
                                        : 'promotion.choose',
                                )}
                            </button>
                        )}
                    </article>
                ))}
            </div>
            {available && (
                <div className="promo-paybar">
                    <p>
                        {t('promotion.total')}{' '}
                        <strong>
                            <Money value={total} />
                        </strong>
                        <span className="promo-selection-count">
                            {t('promotion.selectedCount', { count: selected.length })}
                        </span>
                    </p>
                    <button
                        type="button"
                        className="sg-btn promo-warm-button"
                        disabled={!selected.length || busy}
                        aria-busy={busy}
                        onClick={() => void openPayment()}
                    >
                        {busy
                            ? t('promotion.preparing')
                            : selected.length
                              ? t('promotion.payAmount', { amount: totalLabel })
                              : t('promotion.selectHint')}
                    </button>
                </div>
            )}
            <FormError error={error} />
            {requests.length > 0 && (
                <div className="promo-plans-activity">
                    <p>
                        {pending.length
                            ? t('promotion.pendingCount', { count: pending.length })
                            : t('promotion.historyHint')}
                    </p>
                    <button
                        type="button"
                        className="sg-inline-action promo-history-toggle"
                        aria-expanded={history}
                        aria-controls={`${uid}-history`}
                        onClick={() => setHistory(!history)}
                    >
                        <svg
                            viewBox="0 0 24 24"
                            width="18"
                            height="18"
                            fill="none"
                            stroke="currentColor"
                            strokeWidth="1.6"
                            aria-hidden="true"
                        >
                            <circle cx="12" cy="12" r="8" />
                            <path d="M12 7v5l3 2" />
                        </svg>
                        {t('promotion.paymentHistory')}
                        <span className="promo-history-count">{requests.length}</span>
                    </button>
                </div>
            )}
            {history && (
                <div className="promo-plans-history" id={`${uid}-history`}>
                    <h3>{t('promotion.history')}</h3>
                    <PromotionHistory
                        requests={requests}
                        available={available}
                        listingPublicId={listingPublicId}
                    />
                </div>
            )}
            {checkout?.length ? (
                <PromotionPayment
                    key={checkout
                        .map((value) => value.id)
                        .sort((a, b) => a.localeCompare(b))
                        .join('.')}
                    items={checkout}
                    listingPublicId={listingPublicId}
                    onClose={() => setCheckout(undefined)}
                />
            ) : null}
        </section>
    );
}