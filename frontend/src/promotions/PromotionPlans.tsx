import { useId, useRef, useState, type ReactNode } from 'react';
import { locales, useLanguage } from '../i18n';
import { DateTime, FormError, Money } from '../components/ui';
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
    available,
    requests,
    tariffs,
    children,
}: {
    type: string;
    id: string;
    available: boolean;
    requests: Promotion[];
    tariffs: Tariff[];
    children: ReactNode;
}) {
    const { t, language } = useLanguage();
    const uid = useId();
    const [selection, setSelection] = useState<Kind | null>(null);
    const [checkout, setCheckout] = useState<Promotion>();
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
    const selectedKind = selection ?? pending[0]?.kind;
    const selected = options.find((value) => value.tariff.kind === selectedKind && !value.active);
    const total = selected ? (selected.pending?.price ?? selected.tariff.price) : 0;
    const totalLabel = t('money.amount', {
        amount: new Intl.NumberFormat(locales[language], { maximumFractionDigits: 2 }).format(total),
    });
    async function openPayment() {
        if (lock.current || !available || !selected) return;
        if (selected.pending) {
            setCheckout(selected.pending);
            return;
        }
        lock.current = true;
        setBusy(true);
        setError(undefined);
        try {
            const created = await change<Promotion>(`/api/promotions/listings/${listingTypes[type]}/${id}`, {
                kind: selected.tariff.kind,
                expectedPrice: selected.tariff.price,
            });
            setCheckout(created);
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
                        className={`promo-service-card${selected?.tariff.kind === tariff.kind ? ' is-selected' : ''}`}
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
                            <div className="promo-service-active" role="status">
                                <span>{t('promotion.status.ACTIVE')}</span>
                                {active.endsAt && (
                                    <span className="promo-service-until">
                                        {language === 'ru' && <>{t('promotion.until')} </>}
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
                                aria-pressed={selected?.tariff.kind === tariff.kind}
                                aria-label={t('promotion.selectService', {
                                    service: t(`promotion.kinds.${tariff.kind}`),
                                })}
                                onClick={() => {
                                    setSelection(tariff.kind);
                                    setError(undefined);
                                }}
                            >
                                {t('promotion.choose')}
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
                    </p>
                    <button
                        type="button"
                        className="sg-btn promo-warm-button"
                        disabled={!selected || busy}
                        aria-busy={busy}
                        onClick={() => void openPayment()}
                    >
                        {busy
                            ? t('promotion.preparing')
                            : selected
                              ? t('promotion.payAmount', { amount: totalLabel })
                              : t('promotion.selectHint')}
                    </button>
                </div>
            )}
            <FormError error={error} />
            {requests.length > 0 && (
                <div className="promo-plans-activity">
                    <div>
                        {pending.map((request) => (
                            <p key={request.id}>
                                {t('promotion.pendingSummary', {
                                    service: t(`promotion.kinds.${request.kind}`),
                                    time: new Intl.DateTimeFormat(locales[language], {
                                        hour: '2-digit',
                                        minute: '2-digit',
                                        timeZone: 'Asia/Bishkek',
                                    }).format(new Date(request.createdAt)),
                                })}
                            </p>
                        ))}
                    </div>
                    <button
                        type="button"
                        className="sg-inline-action"
                        aria-expanded={history}
                        aria-controls={`${uid}-history`}
                        onClick={() => setHistory(!history)}
                    >
                        {t('promotion.paymentHistory')}
                    </button>
                </div>
            )}
            {history && (
                <div className="promo-plans-history" id={`${uid}-history`}>
                    <h3>{t('promotion.history')}</h3>
                    {children}
                </div>
            )}
            {checkout && <PromotionPayment item={checkout} onClose={() => setCheckout(undefined)} />}
        </section>
    );
}
