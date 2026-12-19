import { itemSizeLabel } from '../publications/itemSize';
import { OwnerFieldEditor, OwnerTelegram } from '../publications/PublicationContactFields';
import { PublicId } from '../components/PublicId';
import { listingTypes } from '../promotions/api';
import { ListingBadges } from '../promotions/PromotionCard';
import { OwnerPromotions } from '../promotions/PromotionPanels';
import { lazy, Suspense, type ReactNode } from 'react';
import { useLocation, useSearchParams } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';
import { locales, useLanguage } from '../i18n';
import type { Cargo, FreeTransport, Parcel, Publication, PublicationType, Ride, Trip } from '../types';
import {
    DateTime,
    Icon,
    isNotFound,
    ListingPrice,
    NotFound,
    RouteTitle,
    State,
    Status,
} from '../components/ui';
import { BackLink } from '../components/Back';
import { MapBoundary } from '../components/MapBoundary';
import { Panel, PersonLink } from '../publications/actions';
import { TripActions } from '../publications/TripActions';
import { OfferActions } from '../publications/OfferActions';
import FreeTransportDetails from '../free-transport/Details';
import { Photos } from '../components/Photos';
import { FavoriteButton } from '../components/Favorites';
import { TripCapabilities } from '../components/TripCapabilities';
import { cargoVehicle } from '../publications/draft';
import { publicationBackPath } from '../navigation/publicationReturn';
import { useColorName } from '../components/ColorSelect';
import { orderStatus } from '../publications/orderStatus';

const RouteMap = lazy(() =>
    import('../components/RouteMap').then((module) => ({ default: module.RouteMap })),
);
const endpoints: Record<PublicationType, string> = {
    trip: 'trips',
    cargo: 'cargo-requests',
    animals: 'animal-requests',
    parcel: 'parcel-orders',
    ride: 'ride-requests',
    'free-transport': 'free-transports',
};
export default function DetailsPage() {
    const [params] = useSearchParams();
    const location = useLocation();
    const requestedType = (params.get('type') || 'trip') as PublicationType;
    const id = params.get('id') || '';
    const { t, language } = useLanguage();
    const colorName = useColorName();
    const backPath = publicationBackPath(params, location.state);
    const backLink = (
        <BackLink className="sg-inline-action" to={backPath} replace state={{ restoreScroll: true }} />
    );
    const { account } = useSession();
    const result = useQuery({
        queryKey: ['publication', requestedType, id],
        enabled: !!id && Object.hasOwn(endpoints, requestedType),
        queryFn: ({ signal }) =>
            request<Publication>(`/api/${endpoints[requestedType]}/${encodeURIComponent(id)}`, { signal }),
    });
    if (!id || !Object.hasOwn(endpoints, requestedType) || result.isPending || result.isError)
        return (
            <div className="sg-page">
                <div className="sg-container details">
                    {backLink}
                    {!id || !Object.hasOwn(endpoints, requestedType) || isNotFound(result.error) ? (
                        <NotFound title="details.notFoundTitle" text="details.notFoundText" />
                    ) : result.isError ? (
                        <State state="error" retry={() => void result.refetch()} />
                    ) : (
                        <State />
                    )}
                </div>
            </div>
        );
    if (requestedType === 'free-transport')
        return (
            <div className="sg-page">
                <div className="sg-container details">
                    {backLink}
                    <FreeTransportDetails item={result.data as FreeTransport} />
                </div>
            </div>
        );
    const item = result.data as Trip | Cargo | Parcel | Ride;
    const type = 'requestType' in item && item.requestType === 'ANIMALS' ? 'animals' : requestedType;
    const author =
        'driver' in item
            ? item.driver
            : 'client' in item
              ? item.client
              : 'sender' in item
                ? item.sender
                : item.passenger;
    const owner = account?.id === author.id;
    const row = (key: string, content: ReactNode) => (
        <div className="details-info__row" key={key}>
            <dt>{t(key)}</dt>
            <dd>{content}</dd>
        </div>
    );
    const yesNo = (value: boolean) => (
        <span
            className={`details-condition ${value ? 'is-allowed' : 'is-denied'}`}
            role="img"
            aria-label={t(value ? 'common.yes' : 'common.no')}
        >
            <Icon name={value ? 'check' : 'close'} />
        </span>
    );
    const price =
        'pricePerPassenger' in item
            ? item.pricePerPassenger
            : 'desiredPrice' in item
              ? item.desiredPrice
              : item.budget;
    return (
        <div className="sg-page">
            <div className="sg-container details">
                {backLink}
                <div className="details-layout">
                    <div className="details-main">
                        <article className="sg-card details-card">
                            <div className="publication-tools">
                                <PublicId value={item.publicId} />
                                <FavoriteButton type={type} id={item.id} />
                            </div>
                            <div className="details-head">
                                <div className="details-head__chips">
                                    <span className="sg-chip">{t(`orders.types.${type}`)}</span>
                                    <Status
                                        kind={
                                            type === 'parcel'
                                                ? 'parcelOrder'
                                                : type === 'animals'
                                                  ? 'cargo'
                                                  : type
                                        }
                                        status={orderStatus(item)}
                                    />
                                    {owner && <span className="sg-chip">{t('details.yours')}</span>}
                                    <ListingBadges type={listingTypes[type]} id={item.id} />
                                </div>
                                {'cargoType' in item && (
                                    <h1 className="details-head__title">
                                        {item.requestType === 'ANIMALS' ? (
                                            <>
                                                <CatalogLabel
                                                    kind="ANIMAL_TYPE"
                                                    code={item.animalType ?? ''}
                                                />{' '}
                                                · {item.animalCount}
                                            </>
                                        ) : (
                                            item.cargoType
                                        )}
                                    </h1>
                                )}
                                <h2 className="sg-route details-head__route">
                                    <RouteTitle from={item.from} to={item.to} />
                                </h2>
                                <p className="details-head__meta sg-muted">
                                    <DateTime
                                        value={
                                            'date' in item
                                                ? item.time
                                                    ? `${item.date}T${item.time}:00+06:00`
                                                    : item.date
                                                : item.departureAt
                                        }
                                        dateOnly={'date' in item && !item.time}
                                    />
                                </p>
                            </div>
                            <div className="details-map">
                                <MapBoundary>
                                    <Suspense fallback={<State />}>
                                        <RouteMap from={item.from} to={item.to} />
                                    </Suspense>
                                </MapBoundary>
                            </div>
                            <dl className="details-info">
                                {row('search.from', item.from.label)}
                                {row('search.to', item.to.label)}
                                {(!('offeredSeats' in item) || item.offeredSeats > 0) &&
                                    row(
                                        type === 'trip'
                                            ? 'fields.pricePerPassenger'
                                            : type === 'ride'
                                              ? 'fields.desiredPrice'
                                              : 'fields.budget',
                                        <ListingPrice value={price} />,
                                    )}
                                {'vehicle' in item && (
                                    <>
                                        {row(
                                            'freeTransport.vehicle',
                                            `${item.vehicle.brand} ${item.vehicle.model}, ${colorName(item.vehicle.color)}`,
                                        )}
                                        {cargoVehicle(item.vehicle.type) &&
                                            item.offeredSeats <= 1 &&
                                            row('fields.onePassenger', yesNo(item.offeredSeats > 0))}
                                        {row('fields.availableSeats', item.availableSeats)}
                                        {item.allowsParcels &&
                                            row(
                                                'fields.parcelPrice',
                                                <ListingPrice value={item.parcelPrice} />,
                                            )}
                                        {item.allowsPickupAtAddress &&
                                            item.pickupArea &&
                                            row('fields.pickupArea', item.pickupArea)}
                                    </>
                                )}
                                {'weightKg' in item && type !== 'animals' && (
                                    <>
                                        {row(
                                            'fields.weightKg',
                                            t('card.weight', {
                                                weight: new Intl.NumberFormat(locales[language]).format(
                                                    Number(item.weightKg),
                                                ),
                                            }),
                                        )}
                                        {row('fields.dimensions', itemSizeLabel(item, language) || '—')}
                                    </>
                                )}
                                {'vehicleType' in item && (
                                    <>
                                        {row(
                                            'vehicle.fields.type',
                                            item.vehicleType ? (
                                                <CatalogLabel kind="VEHICLE_TYPE" code={item.vehicleType} />
                                            ) : (
                                                t('search.anyTripVehicle')
                                            ),
                                        )}
                                        {'serviceCategory' in item &&
                                            item.serviceCategory &&
                                            row(
                                                'fields.serviceCategory',
                                                <CatalogLabel
                                                    kind="SERVICE_CATEGORY"
                                                    code={item.serviceCategory}
                                                />,
                                            )}
                                        {'loaders' in item &&
                                            type !== 'animals' &&
                                            row('fields.needsLoaders', yesNo(item.loaders > 0))}
                                    </>
                                )}
                                {'category' in item &&
                                    row(
                                        'fields.parcelCategory',
                                        <CatalogLabel kind="PARCEL_CATEGORY" code={item.category} />,
                                    )}
                                {item.contactMethod &&
                                    row('fields.contactMethod', t(`contactMethod.${item.contactMethod}`))}
                                {'passengers' in item && (
                                    <>
                                        {row('fields.passengers', item.passengers)}
                                        {row('fields.baggage', yesNo(item.baggage))}
                                    </>
                                )}
                            </dl>
                            {'vehicle' in item && <TripCapabilities trip={item} />}
                        </article>
                        {owner && type === 'animals' && 'animalCount' in item && item.acceptingOffers && (
                            <Panel title="future.animals.count">
                                <OwnerFieldEditor
                                    key={item.id}
                                    name="animalCount"
                                    initial={String(item.animalCount)}
                                    path={`/api/animal-requests/${item.id}/count`}
                                />
                            </Panel>
                        )}
                        {owner && 'passengers' in item && item.contactMethod === 'TELEGRAM' && (
                            <Panel title="fields.telegramContact">
                                <OwnerTelegram
                                    key={item.id}
                                    id={item.id}
                                    ownerId={author.id}
                                    editable={item.active}
                                />
                            </Panel>
                        )}

                        {owner && (
                            <OwnerPromotions type={type} id={item.id} listingPublicId={item.publicId} />
                        )}
                        {(type === 'cargo' || type === 'animals' || type === 'parcel') && (
                            <Panel title="photos.title">
                                <Photos
                                    ownerType={type === 'parcel' ? 'PARCEL_ORDER' : 'CARGO_REQUEST'}
                                    ownerId={item.id}
                                    editable={owner}
                                />
                            </Panel>
                        )}
                        {'vehicle' in item && <Photos ownerType="VEHICLE" ownerId={item.vehicle.id} />}
                        {'description' in item && (
                            <Panel title="fields.parcelDescription">
                                <p className="details-comment">{item.description}</p>
                            </Panel>
                        )}
                        {'comment' in item && item.comment && (
                            <Panel title="fields.comment">
                                <p className="details-comment">{item.comment}</p>
                            </Panel>
                        )}
                    </div>
                    <aside className="details-aside">
                        <Panel title={type === 'trip' ? 'details.driver' : 'details.client'}>
                            <PersonLink person={author} />
                        </Panel>
                        {type === 'trip' ? (
                            <TripActions trip={item as Trip} />
                        ) : (
                            <OfferActions
                                type={type === 'animals' ? 'cargo' : type}
                                item={item as Cargo | Parcel | Ride}
                            />
                        )}
                    </aside>
                </div>
            </div>
        </div>
    );
}
import { CatalogLabel } from '../components/Catalog';
