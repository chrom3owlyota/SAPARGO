import { AnimalRecipientPanel } from '../components/AnimalRecipient';
import { dateError } from '../components/DateInput';
import { useQuery } from '@tanstack/react-query';
import { allPages } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { Cargo, Offer, Parcel, Ride } from '../types';
import { Action, bishkekDateTime, DateTime, Guest, Money, State, Status } from '../components/ui';
import { CatalogLabel } from '../components/Catalog';
import { Contacts } from '../components/Contacts';
import { ChatLink } from '../chat/ChatLink';
import { OrderHistory } from '../components/OrderHistory';
import { OrderReview } from '../components/Reviews';
import { ReturnOrders } from './RelatedOrders';
import { PublicationEditing } from './PublicationEditing';
import { VehicleRestrictionNotice } from '../components/VehicleRestrictionNotice';
import {
    ActionForm,
    CompletionWait,
    departed,
    Panel,
    PersonLink,
    RolePrompt,
    useOrderAction,
    validPrice,
    type ActionField,
} from './actions';
import { orderStatus } from './orderStatus';

type OfferType = 'cargo' | 'parcel' | 'ride';
const endpoints = { cargo: 'cargo-requests', parcel: 'parcel-orders', ride: 'ride-requests' };
const parentKeys = { cargo: 'cargoRequestId', parcel: 'parcelOrderId', ride: 'rideRequestId' } as const;
export function OfferActions({ type, item }: { type: OfferType; item: Cargo | Parcel | Ride }) {
    const { account, role } = useSession();
    const { t } = useLanguage();
    const act = useOrderAction();
    const author = 'client' in item ? item.client : 'sender' in item ? item.sender : item.passenger;
    const owner = account?.id === author.id;
    const open = item.status === 'OPEN' && ('acceptingOffers' in item ? item.acceptingOffers : item.active);
    const offers = useQuery({
        queryKey: ['offers', account?.id, type, item.id, owner],
        enabled: !!account,
        queryFn: async ({ signal }) =>
            (
                await allPages<Offer>(
                    owner ? `/api/${endpoints[type]}/${item.id}/offers` : `/api/my/${type}-offers`,
                    {},
                    signal,
                )
            ).filter((offer) => offer[parentKeys[type]] === item.id),
    });
    if (!account)
        return (
            <Panel>
                <Guest next={`/details.html?type=${type}&id=${item.id}`} />
            </Panel>
        );
    if (offers.isPending) return <State />;
    if (offers.isError) return <State state="error" retry={() => void offers.refetch()} />;
    const active = offers.data.find((offer) => ['PENDING', 'ACCEPTED'].includes(offer.status));
    const rejected = !owner && offers.data.some((offer) => offer.status === 'REJECTED');
    const selected =
        !owner &&
        offers.data.some(
            (offer) => offer.status === 'ACCEPTED' || (type === 'ride' && offer.status === 'CANCELLED'),
        );
    const assigned = !owner && offers.data.some((offer) => offer.status === 'ACCEPTED');
    const prefix =
        type === 'cargo' ? 'details.offers' : type === 'parcel' ? 'details.parcelOffer' : 'rideOffers';
    const fields: ActionField[] = [
        {
            name: 'price',
            type: 'price',
            label: type === 'ride' ? 'fields.pricePerPassenger' : 'details.offers.priceLabel',
            validate: validPrice,
        },
    ];
    if (type === 'parcel')
        fields.push({
            name: 'pickupAt',
            label: 'details.parcelOffer.pickupAt',
            type: 'datetime-local',
            validate: (value) => {
                const problem = dateError(value.split('T')[0], true, undefined, (item as Parcel).date);
                if (problem) return problem;
                const time = Date.parse(bishkekDateTime(value));
                if (!Number.isFinite(time)) return 'invalid';
                return time <= Date.now() ? 'must_be_future' : '';
            },
        });
    fields.push({ name: 'comment', label: 'fields.comment', type: 'textarea', optional: true });
    const mismatch = type === 'cargo' && account.vehicle?.type !== (item as Cargo).vehicleType;
    const animals = type === 'cargo' && (item as Cargo).requestType === 'ANIMALS';
    const suitable =
        role === 'driver' &&
        !!account.vehicle &&
        !(animals && !account.vehicle.supportsAnimalTransport) &&
        !mismatch;
    const canOffer = !owner && !active && !rejected && open && suitable;
    const emptyHint = offers.data.length
        ? null
        : owner
          ? open
              ? 'details.offers.empty'
              : 'details.offers.emptyClosed'
          : canOffer
            ? 'details.offers.emptyDriver'
            : null;
    const cancelLabel =
        type === 'cargo'
            ? 'details.cargo.cancelTransport'
            : type === 'parcel'
              ? 'details.parcelOrder.cancel'
              : assigned && type === 'ride'
                ? 'rideOffers.refuse'
                : 'rideOffers.cancel';
    const departure =
        'departureAt' in item
            ? item.departureAt
            : offers.data.find((offer) => offer.status === 'ACCEPTED')?.pickupAt;
    return (
        <>
            {(owner || selected) && (
                <Panel title="details.manage.title">
                    {offers.data.some(
                        (offer) =>
                            offer.status === 'ACCEPTED' || (type === 'ride' && offer.status === 'CANCELLED'),
                    ) && (
                        <OrderHistory
                            type={
                                animals
                                    ? 'ANIMALS'
                                    : type === 'parcel'
                                      ? 'PARCEL_ORDER'
                                      : type === 'ride'
                                        ? 'RIDE'
                                        : 'CARGO'
                            }
                            id={item.id}
                        />
                    )}
                    <Status kind={type === 'parcel' ? 'parcelOrder' : type} status={orderStatus(item)} />
                    {assigned && item.status === 'DRIVER_SELECTED' && !departed(departure) && (
                        <CompletionWait at={departure} />
                    )}
                    {assigned && item.status === 'DRIVER_SELECTED' && departed(departure) && (
                        <Action
                            label={
                                type === 'cargo'
                                    ? 'details.cargo.complete'
                                    : type === 'parcel'
                                      ? 'details.parcelOrder.complete'
                                      : 'rideOffers.complete'
                            }
                            confirm={
                                type === 'cargo'
                                    ? 'details.cargo.completeConfirm'
                                    : type === 'parcel'
                                      ? 'details.parcelOrder.completeConfirm'
                                      : 'rideOffers.completeConfirm'
                            }
                            action={() => act(`/api/${endpoints[type]}/${item.id}/complete`)}
                        />
                    )}
                    {((owner && (open || item.status === 'DRIVER_SELECTED')) ||
                        (assigned && item.status === 'DRIVER_SELECTED')) && (
                        <Action
                            label={cancelLabel}
                            confirm={
                                type === 'cargo'
                                    ? 'details.cargo.cancelConfirm'
                                    : type === 'parcel'
                                      ? 'details.parcelOrder.cancelConfirm'
                                      : assigned
                                        ? 'rideOffers.refuseConfirm'
                                        : 'rideOffers.cancelConfirm'
                            }
                            action={() => act(`/api/${endpoints[type]}/${item.id}/cancel`)}
                        />
                    )}
                    {owner && (
                        <PublicationEditing
                            type={animals ? 'animals' : type}
                            id={item.id}
                            state={
                                item.status === 'DRIVER_SELECTED' ? 'locked' : open ? 'editable' : 'closed'
                            }
                        />
                    )}
                </Panel>
            )}
            <Panel
                count={offers.data.length}
                title={
                    owner
                        ? type === 'ride'
                            ? 'rideOffers.title'
                            : 'details.offers.title'
                        : 'details.offers.driverTitle'
                }
            >
                {[...offers.data]
                    .sort((a, b) => Number(a.price) - Number(b.price))
                    .map((offer) => (
                        <article
                            key={offer.id}
                            className={`details-item details-offer${offer.status === 'ACCEPTED' ? ' is-selected' : ''}`}
                        >
                            <div className="details-item__head">
                                <PersonLink person={owner ? offer.driver : author} />
                                <div className="details-offer__price">
                                    <strong>
                                        <Money value={offer.price} />
                                    </strong>
                                    <Status
                                        kind={type === 'parcel' ? 'parcelOffer' : 'offer'}
                                        status={offer.status}
                                    />
                                </div>
                            </div>
                            {offer.vehicle && (
                                <p className="sg-muted">
                                    {offer.vehicle.brand} {offer.vehicle.model} ·{' '}
                                    <CatalogLabel kind="VEHICLE_TYPE" code={offer.vehicle.type} />
                                </p>
                            )}
                            {offer.pickupAt && (
                                <p>
                                    <DateTime value={offer.pickupAt} />
                                </p>
                            )}
                            {offer.comment && <p className="details-item__text">{offer.comment}</p>}
                            {owner && open && offer.status === 'PENDING' && (
                                <Action
                                    label={
                                        type === 'cargo'
                                            ? 'details.offers.accept'
                                            : type === 'parcel'
                                              ? 'details.parcelOffer.choose'
                                              : 'rideOffers.acceptOffer'
                                    }
                                    confirm={
                                        type === 'cargo'
                                            ? 'details.offers.acceptConfirm'
                                            : type === 'parcel'
                                              ? 'details.parcelOffer.chooseConfirm'
                                              : 'rideOffers.acceptConfirm'
                                    }
                                    confirmDetails={
                                        <p>
                                            {offer.driver.name} · <Money value={offer.price} />
                                        </p>
                                    }
                                    variant="primary"
                                    action={() => act(`/api/${type}-offers/${offer.id}/accept`)}
                                />
                            )}
                            {owner && open && offer.status === 'PENDING' && (
                                <Action
                                    label="details.offers.reject"
                                    confirm="details.offers.rejectConfirm"
                                    confirmDetails={
                                        <>
                                            <p>
                                                {offer.driver.name} · <Money value={offer.price} />
                                            </p>
                                            <p className="sg-muted">{t('details.offers.rejectNote')}</p>
                                        </>
                                    }
                                    action={() => act(`/api/${type}-offers/${offer.id}/reject`)}
                                />
                            )}
                            {!owner && offer.status === 'REJECTED' && (
                                <p className="details-hint">{t('details.offers.rejectedHint')}</p>
                            )}
                            {!owner && open && offer.status === 'PENDING' && (
                                <Action
                                    label={
                                        type === 'ride' ? 'rideOffers.withdrawOffer' : `${prefix}.withdraw`
                                    }
                                    confirm={
                                        type === 'ride'
                                            ? 'rideOffers.withdrawConfirm'
                                            : `${prefix}.withdrawConfirm`
                                    }
                                    action={() => act(`/api/${type}-offers/${offer.id}/withdraw`)}
                                />
                            )}
                            {offer.status === 'ACCEPTED' &&
                                ['DRIVER_SELECTED', 'COMPLETED'].includes(item.status) && (
                                    <Contacts
                                        path={
                                            type === 'ride'
                                                ? `/api/ride-requests/${item.id}/contacts`
                                                : `/api/${type}-offers/${offer.id}/contacts`
                                        }
                                    />
                                )}
                            {offer.status === 'ACCEPTED' &&
                                ['DRIVER_SELECTED', 'COMPLETED'].includes(item.status) && (
                                    <ChatLink
                                        type={
                                            type === 'ride'
                                                ? 'RIDE'
                                                : type === 'parcel'
                                                  ? 'PARCEL_ORDER'
                                                  : (item as Cargo).requestType === 'ANIMALS'
                                                    ? 'ANIMALS'
                                                    : 'CARGO'
                                        }
                                        id={item.id}
                                    />
                                )}
                            {offer.status === 'ACCEPTED' && item.status === 'COMPLETED' && (
                                <OrderReview
                                    type={type === 'parcel' ? 'parcelOrder' : type}
                                    id={item.id}
                                    recipient={owner ? offer.driver : author}
                                />
                            )}
                        </article>
                    ))}
                {emptyHint && <p className="details-hint details-offers__empty">{t(emptyHint)}</p>}
                {!owner &&
                    !active &&
                    !rejected &&
                    open &&
                    (role !== 'driver' || !account.vehicle ? (
                        <RolePrompt driver />
                    ) : animals && !account.vehicle.supportsAnimalTransport ? (
                        <p className="details-hint">{t('animals.vehicleRequired')}</p>
                    ) : mismatch ? (
                        <p className="details-hint">{t('details.offers.typeMismatch')}</p>
                    ) : account.vehicleRestriction ? (
                        <VehicleRestrictionNotice action="offer" />
                    ) : (
                        <ActionForm
                            fields={fields}
                            label={
                                type === 'ride'
                                    ? 'rideOffers.sendOffer'
                                    : type === 'parcel'
                                      ? 'details.parcelOffer.send'
                                      : 'details.offers.send'
                            }
                            needsPhone
                            submit={(values) =>
                                act(`/api/${endpoints[type]}/${item.id}/offers`, {
                                    ...values,
                                    comment: values.comment || null,
                                    ...(type === 'parcel'
                                        ? { pickupAt: bishkekDateTime(String(values.pickupAt)) }
                                        : {}),
                                })
                            }
                        />
                    ))}
                {!open &&
                    !active &&
                    (item.status === 'OPEN' ? (
                        <p className="details-hint">{t('details.closedByTime')}</p>
                    ) : (
                        <Status kind={type === 'parcel' ? 'parcelOrder' : type} status={item.status} />
                    ))}
            </Panel>
            {(type === 'parcel' || type === 'cargo') &&
                (owner || (assigned && ['DRIVER_SELECTED', 'COMPLETED'].includes(item.status))) && (
                    <AnimalRecipientPanel
                        id={item.id}
                        endpoint={animals ? 'animal-requests' : endpoints[type]}
                        prefix={animals ? 'animalRecipient' : 'deliveryRecipient'}
                    />
                )}
            {selected && item.status === 'COMPLETED' && <ReturnOrders from={item.from} to={item.to} />}
        </>
    );
}