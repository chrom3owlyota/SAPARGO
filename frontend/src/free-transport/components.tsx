import { PublicId } from '../components/PublicId';
import { PromotionCard } from '../promotions/PromotionCard';
import type { Effect } from '../promotions/api';
import { FavoriteButton } from '../components/Favorites';
import { PhotoPreview } from '../components/Photos';
import { RatingBadge } from '../components/RatingBadge';
import { Link } from 'react-router';
import { usePublicationLink } from '../navigation/publicationReturn';
import { useLanguage } from '../i18n';
import { useColorName } from '../components/ColorSelect';
import { CatalogLabel } from '../components/Catalog';
import { Avatar, DateTime, Money, RouteTitle, Status } from '../components/ui';
import type { FreeTransport, Vehicle } from '../types';

export function VehicleLabel({ vehicle }: { vehicle: Vehicle }) {
    const colorName = useColorName();
    return (
        <span>
            <CatalogLabel kind="VEHICLE_TYPE" code={vehicle.type} /> · {vehicle.brand} {vehicle.model},{' '}
            {colorName(vehicle.color)}
        </span>
    );
}
export function LocationTitle({ item }: { item: FreeTransport }) {
    return item.mode === 'AREA' ? <>{item.area?.label}</> : <RouteTitle from={item.from} to={item.to} />;
}
export function Price({ item }: { item: Pick<FreeTransport, 'price' | 'priceUnit'> }) {
    const { t } = useLanguage();
    return item.priceUnit === 'NEGOTIABLE' ? (
        <span>{t('freeTransport.priceUnits.NEGOTIABLE')}</span>
    ) : (
        <span>
            <Money value={item.price} /> {t(`freeTransport.priceSuffix.${item.priceUnit}`)}
        </span>
    );
}
export function Period({ item }: { item: Pick<FreeTransport, 'availableFrom' | 'availableUntil'> }) {
    const { t } = useLanguage();
    return (
        <ul className="sg-meta free-transport-period">
            {(['availableFrom', 'availableUntil'] as const).map((key) => (
                <li key={key}>
                    {t(`freeTransport.${key}`)}:{' '}
                    {item[key] ? <DateTime value={item[key]} /> : t('create.preview.noDate')}
                </li>
            ))}
        </ul>
    );
}
export function TransportStatus({ item }: { item: FreeTransport }) {
    return (
        <Status
            kind="freeTransport"
            status={item.status === 'OPEN' && !item.active ? 'EXPIRED' : item.status}
        />
    );
}
export function FreeTransportCard({ item, effects }: { item: FreeTransport; effects?: Effect[] }) {
    const { t } = useLanguage();
    const publicationLink = usePublicationLink();
    return (
        <PromotionCard id={item.id} type="FREE_TRANSPORT" effects={effects}>
            <div className="publication-tools">
                <PublicId value={item.publicId} />
                <FavoriteButton type="free-transport" id={item.id} />
            </div>
            <div className="feed-card__top">
                <span className="sg-chip">{t('freeTransport.title')}</span>
                <span className="sg-muted">{t(`freeTransport.modes.${item.mode}`)}</span>
            </div>
            <PhotoPreview ownerType="VEHICLE" ownerId={item.vehicle.id} />
            <h3 className="sg-route">
                <LocationTitle item={item} />
            </h3>
            <Period item={item} />
            <p>
                <VehicleLabel vehicle={item.vehicle} />
            </p>
            <div className="feed-card__person">
                <Avatar name={item.driver.name} userId={item.driver.id} />
                <span>{item.driver.name}</span>
                <RatingBadge userId={item.driver.id} />
            </div>
            <div className="feed-card__footer">
                <strong className="feed-card__price">
                    <Price item={item} />
                </strong>
                <Link
                    className="sg-btn sg-btn--outline sg-btn--sm feed-card__details"
                    to={publicationLink(`/details.html?type=free-transport&id=${item.id}`)}
                >
                    {t('card.details')}
                </Link>
            </div>
        </PromotionCard>
    );
}
