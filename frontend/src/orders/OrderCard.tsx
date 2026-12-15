import { PublicId } from '../components/PublicId';
import { Link } from 'react-router';
import type { Person, Place, Vehicle } from '../types';
import { locales, useLanguage } from '../i18n';
import { Avatar, DateTime, Icon, Money, RouteTitle } from '../components/ui';
import { OrderReview } from '../components/Reviews';
import { TripReviews } from './TripReviews';
import { VehicleArt } from '../components/VehicleArt';
import { usePublicationLink } from '../navigation/publicationReturn';

export interface OrderRecord {
    id: string;
    publicId: string;
    type: string;
    group: string;
    statusKey: string;
    publication: boolean;
    hasOrder?: boolean;
    route: { mode?: string; area?: Place | null; from: Place | null; to: Place | null };
    price: string | number | null;
    priceKey: string;
    description?: string | null;
    dimensions?: string | null;
    weightKg?: string | number;
    date?: string;
    departureAt?: string;
    period?: { availableFrom: string; availableUntil: string } | null;
    person?: Person | null;
    vehicle?: Vehicle | null;
    review?: { type: string; id: string; recipient: Person } | null;
    reviewTripId?: string | null;
    offerCount?: number;
    requestCount?: number;
    confirmedCount?: number;
    href: string;
    actionKey: string;
}
export function OrderCard({ record }: { record: OrderRecord }) {
    const { t, language } = useLanguage();
    const publicationLink = usePublicationLink();
    const status =
        record.group === 'history' || (record.publication && !record.hasOrder)
            ? record.statusKey
            : `orders.groups.${record.group}`;
    const price = record.price != null && record.price !== '';
    return (
        <article
            className={`sg-card order-card feed-card--linked order-card--${record.group}`}
            data-order-id={record.id}
        >
            <div className="order-card__top">
                <span className={`order-card__status order-card__status--${record.group}`}>
                    <span className="order-card__dot" />
                    {t(status)}
                </span>
                <span className="order-card__type sg-muted">{t(`orders.types.${record.type}`)}</span>
            </div>
            <PublicId value={record.publicId} />
            <div className="order-card__heading">
                <h3 className="order-card__route">
                    {record.route.mode === 'AREA' ? (
                        record.route.area?.label
                    ) : (
                        <RouteTitle from={record.route.from} to={record.route.to} />
                    )}
                </h3>
                {price && (
                    <div className="order-card__price">
                        <strong>
                            <Money value={record.price} />
                        </strong>
                        <small className="sg-muted">{t(record.priceKey)}</small>
                    </div>
                )}
            </div>
            {(record.description || record.weightKg != null) && (
                <p className="order-card__description sg-muted">
                    {record.description}
                    {record.weightKg != null && (
                        <span>
                            {t('card.weight', {
                                weight: new Intl.NumberFormat(locales[language]).format(
                                    Number(record.weightKg),
                                ),
                            })}
                        </span>
                    )}
                </p>
            )}
            {record.dimensions && <p className="order-card__description sg-muted">{record.dimensions}</p>}
            {(record.date || record.departureAt) && (
                <p className="order-card__date sg-muted">
                    <DateTime value={record.departureAt || record.date!} dateOnly={!record.departureAt} />
                </p>
            )}
            {record.period && (
                <p className="order-card__date sg-muted">
                    <DateTime value={record.period.availableFrom} /> ·{' '}
                    <DateTime value={record.period.availableUntil} />
                </p>
            )}
            {!price && record.priceKey === 'freeTransport.priceUnits.NEGOTIABLE' && (
                <p className="sg-muted">{t(record.priceKey)}</p>
            )}
            {(['offerCount', 'requestCount', 'confirmedCount'] as const).map((key, index) =>
                record[key] ? (
                    <p key={key} className="order-card__count">
                        {t(`orders.${['offers', 'requests', 'confirmed'][index]}`, { count: record[key] })}
                    </p>
                ) : null,
            )}
            {(record.person || record.vehicle) && (
                <div className="order-card__person">
                    {record.person && <Avatar name={record.person.name} userId={record.person.id} />}
                    <div className="order-card__person-text">
                        {record.person && <span>{record.person.name}</span>}
                        {record.vehicle && (
                            <span className="sg-muted">
                                {record.vehicle.brand} {record.vehicle.model}
                            </span>
                        )}
                    </div>
                    {record.vehicle && <VehicleArt type={record.vehicle.type} />}
                </div>
            )}
            <Link
                className={`sg-btn feed-card__details ${record.group === 'attention' ? 'sg-btn--primary order-card__primary' : 'sg-btn--ghost order-card__open'}`}
                to={publicationLink(record.href)}
            >
                {t(record.actionKey)}
                <Icon name="chevron-right" size={20} />
            </Link>
            {record.review && <OrderReview {...record.review} />}
            {record.reviewTripId && <TripReviews tripId={record.reviewTripId} />}
        </article>
    );
}