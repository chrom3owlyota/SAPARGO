import { useId, useState } from 'react';
import { useLanguage } from '../i18n';
import { DateTime, Icon, Money } from '../components/ui';
import { Pager } from '../admin/common';
import { PaymentHistory } from './PaymentHistory';
import { PromotionPayment } from './PromotionPayment';
import type { Promotion } from './api';

export function PromotionHistory({
    requests,
    available,
    listingPublicId,
}: {
    requests: Promotion[];
    available: boolean;
    listingPublicId: string;
}) {
    const { t } = useLanguage();
    const uid = useId();
    const [page, setPage] = useState(0);
    const [expanded, setExpanded] = useState<string>();
    const [checkout, setCheckout] = useState<Promotion>();
    const current = Math.min(page, Math.max(0, Math.ceil(requests.length / 5) - 1));
    const items = requests.slice(current * 5, (current + 1) * 5);
    return (
        <>
            <ul className="promo-history-list">
                {items.map((item) => (
                    <li key={item.id} className="promo-history-record">
                        <div className="promo-history-record-top">
                            <div className="promo-history-record-title">
                                <h4>{t(`promotion.kinds.${item.kind}`)}</h4>
                                <p>
                                    {t(
                                        item.status === 'ACTIVE'
                                            ? 'promotion.historyUntil'
                                            : item.demoPaidAt
                                              ? 'promotion.paidOn'
                                              : 'promotion.created',
                                    )}{' '}
                                    <DateTime
                                        value={
                                            item.status === 'ACTIVE' && item.endsAt
                                                ? item.endsAt
                                                : (item.demoPaidAt ?? item.createdAt)
                                        }
                                    />
                                </p>
                            </div>
                            <div className="promo-history-record-meta">
                                <span>
                                    <Money value={item.price} />
                                </span>
                                <span className={`promo-history-status is-${item.status.toLowerCase()}`}>
                                    {t(`promotion.status.${item.status}`)}
                                </span>
                            </div>
                            <button
                                type="button"
                                className="promo-history-details-button"
                                aria-label={t('promotion.historyDetails', {
                                    service: t(`promotion.kinds.${item.kind}`),
                                })}
                                aria-expanded={expanded === item.id}
                                aria-controls={`${uid}-${item.id}`}
                                onClick={() => setExpanded(expanded === item.id ? undefined : item.id)}
                            >
                                <Icon name="chevron-down" size={18} />
                            </button>
                        </div>
                        {expanded === item.id && (
                            <div className="promo-history-record-details" id={`${uid}-${item.id}`}>
                                {item.startsAt && item.endsAt && (
                                    <p>
                                        {t('promotion.period')}: <DateTime value={item.startsAt} /> —{' '}
                                        <DateTime value={item.endsAt} />
                                    </p>
                                )}
                                {item.terminationReason && (
                                    <p>
                                        {t('promotion.stopped')}:{' '}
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
                                        {item.terminatedAt && (
                                            <>
                                                {' '}
                                                · <DateTime value={item.terminatedAt} />
                                            </>
                                        )}
                                    </p>
                                )}
                                <PaymentHistory id={item.id} />
                                {available && item.status === 'AWAITING_PAYMENT' && (
                                    <button
                                        type="button"
                                        className="sg-btn promo-warm-button promo-history-pay"
                                        onClick={() => setCheckout(item)}
                                    >
                                        {t('promotion.pay')}
                                    </button>
                                )}
                            </div>
                        )}
                    </li>
                ))}
            </ul>
            <Pager
                page={current}
                data={{ items, page: current, size: 5, totalElements: requests.length }}
                setPage={setPage}
            />
            {checkout && (
                <PromotionPayment
                    key={checkout.id}
                    item={checkout}
                    listingPublicId={listingPublicId}
                    onClose={() => setCheckout(undefined)}
                />
            )}
        </>
    );
}
