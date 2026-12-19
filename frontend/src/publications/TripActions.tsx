import { dimensionLabel } from './itemSize';
import { AnimalRecipientPanel } from '../components/AnimalRecipient';
import { PublicId } from '../components/PublicId';
import { useQuery } from '@tanstack/react-query';
import { allPages } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { Trip, TripRequest } from '../types';
import { Action, Guest, Money, State, Status } from '../components/ui';
import { Contacts } from '../components/Contacts';
import { ChatLink } from '../chat/ChatLink';
import { Photos } from '../components/Photos';
import { OrderHistory } from '../components/OrderHistory';
import { ReviewEditor } from '../components/Reviews';
import { RouteMatches, ReturnOrders } from './RelatedOrders';
import { cargoVehicle } from './draft';
import {
    ActionForm,
    CompletionWait,
    departed,
    Panel,
    PersonLink,
    RolePrompt,
    useOrderAction,
} from './actions';
import { PublicationEditing } from './PublicationEditing';

export function TripActions({ trip }: { trip: Trip }) {
    const { account, role } = useSession();
    const { t, language } = useLanguage();
    const act = useOrderAction();
    const owner = account?.id === trip.driver.id;
    const cargo = cargoVehicle(trip.vehicle.type);
    const cargoSeats = cargo && trip.offeredSeats <= 1;
    const occupied = trip.offeredSeats - trip.availableSeats;
    const capacity = trip.vehicle.passengerCapacity;
    const maxSeats = cargo ? Math.min(1, capacity) : capacity;
    const changeSeats = (offeredSeats: number) =>
        act(`/api/trips/${trip.id}/seats`, { offeredSeats }, 'PATCH');
    const requests = useQuery({
        queryKey: ['trip-requests', account?.id, trip.id, owner],
        enabled: !!account,
        queryFn: async ({ signal }) => {
            const [passengers, parcels] = await Promise.all([
                allPages<TripRequest>(
                    owner ? `/api/trips/${trip.id}/passenger-requests` : '/api/my/passenger-requests',
                    {},
                    signal,
                ),
                allPages<TripRequest>(
                    owner ? `/api/trips/${trip.id}/parcel-requests` : '/api/my/parcel-requests',
                    {},
                    signal,
                ),
            ]);
            return {
                passengers: passengers.filter((entry) => entry.tripId === trip.id),
                parcels: parcels.filter((entry) => entry.tripId === trip.id),
            };
        },
    });
    if (!account)
        return (
            <Panel>
                <Guest next={`/details.html?type=trip&id=${trip.id}`} />
            </Panel>
        );
    if (requests.isPending) return <State />;
    if (requests.isError) return <State state="error" retry={() => void requests.refetch()} />;
    const passengerActive = requests.data.passengers.some((entry) =>
        ['PENDING', 'CONFIRMED'].includes(entry.status),
    );
    const confirmed = [...requests.data.passengers, ...requests.data.parcels].some(
        (entry) => entry.status === 'CONFIRMED',
    );
    const parcelActive = requests.data.parcels.some((entry) =>
        ['WAITING_PRICE', 'PRICE_OFFERED', 'CONFIRMED'].includes(entry.status),
    );
    return (
        <>
            {owner && (
                <Panel title="details.manage.title">
                    {trip.status === 'PUBLISHED' && (
                        <>
                            {trip.acceptingRequests && (
                                <>
                                    <p className="details-hint">
                                        {t('details.manage.seatsSummary', {
                                            occupied,
                                            available: trip.availableSeats,
                                        })}
                                    </p>
                                    {cargoSeats
                                        ? trip.offeredSeats === 0
                                            ? trip.vehicle.passengerCapacity > 0 && (
                                                  <Action
                                                      label="details.manage.allowPassenger"
                                                      action={() => changeSeats(1)}
                                                  />
                                              )
                                            : trip.allowsParcels &&
                                              trip.availableSeats > 0 && (
                                                  <Action
                                                      label="details.manage.disallowPassenger"
                                                      action={() => changeSeats(0)}
                                                  />
                                              )
                                        : occupied <= maxSeats && (
                                              <ActionForm
                                                  fields={[
                                                      {
                                                          name: 'offeredSeats',
                                                          label: 'fields.offeredSeats',
                                                          initial: String(
                                                              Math.min(trip.offeredSeats, maxSeats),
                                                          ),
                                                          validate: (value) =>
                                                              value === '0' && !trip.allowsParcels
                                                                  ? 'trip_needs_capability'
                                                                  : /^\d+$/.test(value) &&
                                                                      Number(value) >= occupied &&
                                                                      Number(value) <= maxSeats
                                                                    ? ''
                                                                    : 'out_of_range',
                                                      },
                                                  ]}
                                                  label="details.manage.saveSeats"
                                                  submit={(values) =>
                                                      act(
                                                          `/api/trips/${trip.id}/seats`,
                                                          { offeredSeats: Number(values.offeredSeats) },
                                                          'PATCH',
                                                      )
                                                  }
                                              />
                                          )}
                                </>
                            )}
                            {departed(trip.departureAt) ? (
                                <Action
                                    label="details.manage.complete"
                                    confirm="details.manage.completeConfirm"
                                    action={() => act(`/api/trips/${trip.id}/complete`)}
                                />
                            ) : (
                                <CompletionWait at={trip.departureAt} />
                            )}
                            <Action
                                label="details.manage.cancelTrip"
                                confirm="details.manage.cancelTripConfirm"
                                action={() => act(`/api/trips/${trip.id}/cancel`)}
                            />
                        </>
                    )}
                    <PublicationEditing
                        type="trip"
                        id={trip.id}
                        state={!trip.acceptingRequests ? 'closed' : confirmed ? 'locked' : 'editable'}
                        lockedText="details.edit.lockedTrip"
                    />
                </Panel>
            )}
            <Panel
                title={owner ? 'details.manage.passengersTitle' : 'details.passenger.title'}
                collapsible={owner}
                count={owner ? requests.data.passengers.length : undefined}
            >
                {requests.data.passengers.map((entry) => (
                    <article className="details-item" key={entry.id} id={`request-${entry.id}`}>
                        <PublicId value={entry.publicId} />
                        <div className="details-item__head">
                            {owner && entry.passenger && <PersonLink person={entry.passenger} />}
                            <Status kind="passenger" status={entry.status} />
                            <OrderHistory type="PASSENGER" id={entry.id} />
                        </div>
                        {entry.agreedPrice != null && (
                            <p>
                                {t('freeTransport.requests.agreedPrice')}{' '}
                                <strong>
                                    <Money value={entry.agreedPrice} />
                                </strong>
                            </p>
                        )}
                        {owner && entry.status === 'PENDING' && trip.acceptingRequests && (
                            <>
                                {trip.pricePerPassenger == null ? (
                                    <ActionForm
                                        fields={[
                                            {
                                                name: 'agreedPrice',
                                                label: 'freeTransport.requests.agreedPrice',
                                                type: 'price',
                                                priceType: 'trip',
                                            },
                                        ]}
                                        label="details.manage.confirm"
                                        submit={(values) =>
                                            act(`/api/passenger-requests/${entry.id}/confirm`, values)
                                        }
                                    />
                                ) : (
                                    <Action
                                        label="details.manage.confirm"
                                        variant="primary"
                                        action={() => act(`/api/passenger-requests/${entry.id}/confirm`)}
                                    />
                                )}
                                <Action
                                    label="details.manage.reject"
                                    confirm="details.manage.rejectConfirm"
                                    action={() => act(`/api/passenger-requests/${entry.id}/reject`)}
                                />
                            </>
                        )}
                        {((!owner && ['PENDING', 'CONFIRMED'].includes(entry.status)) ||
                            (owner && entry.status === 'CONFIRMED')) && (
                            <Action
                                label="details.passenger.cancel"
                                confirm={
                                    owner
                                        ? 'details.passenger.ownerCancelConfirm'
                                        : 'details.passenger.cancelConfirm'
                                }
                                action={() => act(`/api/passenger-requests/${entry.id}/cancel`)}
                            />
                        )}
                        {['CONFIRMED', 'COMPLETED'].includes(entry.status) && (
                            <Contacts path={`/api/passenger-requests/${entry.id}/contacts`} />
                        )}
                        {['CONFIRMED', 'COMPLETED'].includes(entry.status) && (
                            <ChatLink type="PASSENGER" id={entry.id} />
                        )}
                        {entry.status === 'COMPLETED' && (
                            <ReviewEditor
                                type="passenger"
                                id={entry.id}
                                state={entry}
                                recipient={owner ? entry.passenger! : trip.driver}
                            />
                        )}
                    </article>
                ))}
                {!owner &&
                    !passengerActive &&
                    (trip.acceptingRequests && trip.offeredSeats > 0 && trip.availableSeats > 0 ? (
                        role === 'driver' ? (
                            <RolePrompt />
                        ) : (
                            <div className="booking-action">
                                <p className="booking-action__hint">
                                    {t('details.passenger.confirmationHint')}
                                </p>
                                <ActionForm
                                    fields={[]}
                                    label="details.passenger.send"
                                    needsPhone
                                    submit={() => act(`/api/trips/${trip.id}/passenger-requests`)}
                                />
                            </div>
                        )
                    ) : (
                        <p className="details-hint">
                            {t(
                                trip.status === 'COMPLETED'
                                    ? 'details.manage.completed'
                                    : trip.status === 'CANCELLED'
                                      ? 'details.manage.tripCancelled'
                                      : !trip.offeredSeats
                                        ? 'details.passenger.noPassengers'
                                        : !trip.availableSeats
                                          ? 'details.passenger.noSeats'
                                          : 'details.closedByTime',
                            )}
                        </p>
                    ))}
                {owner && !requests.data.passengers.length && (
                    <p className="details-hint">{t('details.manage.noPassengers')}</p>
                )}
            </Panel>
            {(trip.allowsParcels || requests.data.parcels.length > 0) && (
                <Panel
                    title={owner ? 'details.manage.parcelsTitle' : 'details.parcel.title'}
                    collapsible={owner}
                    count={owner ? requests.data.parcels.length : undefined}
                >
                    {requests.data.parcels.map((entry) => (
                        <article className="details-item" key={entry.id} id={`request-${entry.id}`}>
                            <PublicId value={entry.publicId} />
                            <div className="details-item__head">
                                {owner && entry.sender && <PersonLink person={entry.sender} />}
                                <Status kind="parcel" status={entry.status} />
                            </div>
                            <p className="details-item__text">{entry.description}</p>
                            {dimensionLabel(entry.size, language) && (
                                <p className="details-comment">{dimensionLabel(entry.size, language)}</p>
                            )}
                            {(!owner || ['CONFIRMED', 'COMPLETED'].includes(entry.status)) && (
                                <AnimalRecipientPanel
                                    id={entry.id}
                                    endpoint="parcel-requests"
                                    prefix="deliveryRecipient"
                                />
                            )}
                            <Photos ownerType="PARCEL_REQUEST" ownerId={entry.id} editable={!owner} />
                            <OrderHistory type="PARCEL" id={entry.id} />
                            {entry.price != null && <Money value={entry.price} />}
                            {owner && entry.status === 'WAITING_PRICE' && (
                                <>
                                    <ActionForm
                                        fields={[
                                            {
                                                name: 'price',
                                                label: 'details.parcel.priceLabel',
                                                type: 'price',
                                                priceType: 'parcel',
                                            },
                                        ]}
                                        label="details.parcel.quote"
                                        submit={(values) =>
                                            act(`/api/parcel-requests/${entry.id}/quote`, values)
                                        }
                                    />
                                    <Action
                                        label="details.parcel.reject"
                                        confirm="details.parcel.rejectConfirm"
                                        action={() => act(`/api/parcel-requests/${entry.id}/reject`)}
                                    />
                                </>
                            )}
                            {!owner && entry.status === 'PRICE_OFFERED' && (
                                <>
                                    <Action
                                        label="details.parcel.accept"
                                        variant="primary"
                                        action={() => act(`/api/parcel-requests/${entry.id}/accept`)}
                                    />
                                    <Action
                                        label="details.parcel.decline"
                                        confirm="details.parcel.declineConfirm"
                                        action={() => act(`/api/parcel-requests/${entry.id}/reject`)}
                                    />
                                </>
                            )}
                            {(owner
                                ? entry.status === 'CONFIRMED'
                                : ['WAITING_PRICE', 'PRICE_OFFERED', 'CONFIRMED'].includes(entry.status)) && (
                                <Action
                                    label="details.parcel.cancel"
                                    confirm="details.parcel.cancelConfirm"
                                    action={() => act(`/api/parcel-requests/${entry.id}/cancel`)}
                                />
                            )}
                            {['CONFIRMED', 'COMPLETED'].includes(entry.status) && (
                                <Contacts path={`/api/parcel-requests/${entry.id}/contacts`} />
                            )}
                            {['CONFIRMED', 'COMPLETED'].includes(entry.status) && (
                                <ChatLink type="PARCEL" id={entry.id} />
                            )}
                            {entry.status === 'COMPLETED' && (
                                <ReviewEditor
                                    type="parcel"
                                    id={entry.id}
                                    state={entry}
                                    recipient={owner ? entry.sender! : trip.driver}
                                />
                            )}
                        </article>
                    ))}
                    {!owner &&
                        trip.allowsParcels &&
                        trip.acceptingRequests &&
                        !parcelActive &&
                        (role === 'driver' ? (
                            <RolePrompt />
                        ) : (
                            <ActionForm
                                fields={[
                                    {
                                        name: 'description',
                                        label: 'details.parcel.descriptionLabel',
                                        type: 'textarea',
                                    },
                                ]}
                                label="details.parcel.send"
                                shipment
                                needsPhone
                                submit={(values) => act(`/api/trips/${trip.id}/parcel-requests`, values)}
                            />
                        ))}
                    {owner && !requests.data.parcels.length && <p>{t('details.manage.noParcels')}</p>}
                </Panel>
            )}
            {owner && trip.acceptingRequests && <RouteMatches trip={trip} />}
            {owner && trip.status === 'COMPLETED' && <ReturnOrders from={trip.from} to={trip.to} />}
        </>
    );
}
