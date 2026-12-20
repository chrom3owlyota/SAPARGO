package kg.attractor.sapargo.service.impl;

import org.jspecify.annotations.Nullable;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.models.enums.NotificationType;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.PublicVehicleResponse;
import kg.attractor.sapargo.dto.RideOfferCreateRequest;
import kg.attractor.sapargo.dto.RideOfferResponse;
import kg.attractor.sapargo.dto.TransportContactsResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.RideOffer;
import kg.attractor.sapargo.models.RideRequest;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.VehicleSnapshot;
import kg.attractor.sapargo.models.enums.RideOfferStatus;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import kg.attractor.sapargo.repository.RideOfferRepository;
import kg.attractor.sapargo.repository.RideRequestRepository;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.RideOfferService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.VehicleService;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.conflict;
import static kg.attractor.sapargo.service.impl.OfferMapper.forbidden;
import static kg.attractor.sapargo.service.impl.OfferMapper.hasPhone;
import static kg.attractor.sapargo.service.impl.OfferMapper.notFound;
import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.toContacts;
import static kg.attractor.sapargo.service.impl.OfferMapper.toPage;
import static kg.attractor.sapargo.service.impl.OfferMapper.toPublicVehicle;
import static kg.attractor.sapargo.service.impl.OfferMapper.toSummary;
import static kg.attractor.sapargo.service.impl.OfferMapper.trimToNull;

@Service
@Transactional(readOnly = true)
public class RideOfferServiceImpl implements RideOfferService {
    private final NotificationService eventNotifications;


    private final RideOfferRepository offers;
    private final RideRequestRepository requests;
    private final VehicleService vehicles;
    private final UserService users;
    private final RestrictionService restrictions;
    private final Clock clock;




    public RideOfferServiceImpl(
            RideOfferRepository offers,
            RideRequestRepository requests,
            VehicleService vehicles,
            UserService users,
            RestrictionService restrictions,
                                @Nullable NotificationService eventNotifications) {
        this.eventNotifications = eventNotifications;
        this.offers = offers;
        this.requests = requests;
        this.vehicles = vehicles;
        this.users = users;
        this.restrictions = restrictions;
        this.clock = Clock.systemUTC();
    }


    @Override
    @Transactional
    public RideOfferResponse create(UUID rideRequestId, RideOfferCreateRequest request) {
        User driver = users.getCurrentUser();
        restrictions.requireCanAct(driver);

        RideRequest ride = requests.findByIdForUpdate(rideRequestId)
                .orElseThrow(OfferMapper::notFound);

        if (ride.getPassenger().getId().equals(driver.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "self_request");
        }

        if (!hasPhone(driver)) {
            throw conflict("phone_required");
        }

        Vehicle vehicle = vehicles.findUsableByOwnerIdForUpdate(driver.getId());
        requireCapacity(vehicle, ride);

        if (ride.getStatus() != RideRequestStatus.OPEN
                || !ride.getDepartureAt().isAfter(OffsetDateTime.now(clock))
                || ride.getRemovedAt() != null
                || restrictions.isRestricted(ride.getPassenger().getId())) {
            throw conflict("publication_closed");
        }

        boolean hasActiveOffer =
                offers.existsByRideRequest_IdAndDriver_IdAndStatusIn(
                        rideRequestId,
                        driver.getId(),
                        EnumSet.of(
                                RideOfferStatus.PENDING,
                                RideOfferStatus.ACCEPTED
                        )
                );

        if (hasActiveOffer) {
            throw conflict("duplicate_offer");
        }

        if (offers.existsByRideRequest_IdAndDriver_IdAndStatusIn(
                rideRequestId, driver.getId(), EnumSet.of(RideOfferStatus.REJECTED))) {
            throw conflict("offer_rejected");
        }

        restrictions.requireDriverAvailable(driver);
        RideOffer offer = new RideOffer();
        offer.setRideRequest(ride);
        offer.setDriver(driver);
        offer.setVehicleSnapshot(VehicleSnapshot.from(vehicle));
        request.requireValidPrices();
        offer.setPrice(OfferMapper.money(request.price()));
        offer.setComment(OfferMapper.trimToNull(request.comment()));
        offer.setStatus(RideOfferStatus.PENDING);

        RideOfferResponse result = response(offers.saveAndFlush(offer));
        if (eventNotifications != null) eventNotifications.send(ride.getPassenger(), driver,
                NotificationType.OFFER_RECEIVED, "RIDE_OFFER", offer.getId(),
                "/details.html?type=ride&id=" + ride.getId(), null);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RideOfferResponse> findByRideRequest(
            UUID rideRequestId, int page, int size
    ) {
        User user = users.getCurrentUser();

        RideRequest ride = requests.findWithPassengerById(rideRequestId)
                .orElseThrow(OfferMapper::notFound);

        if (!ride.getPassenger().getId().equals(user.getId())) {
            throw forbidden();
        }

        Page<RideOffer> result = offers.findByRideRequestId(
                rideRequestId, pageRequest(page, size)
        );

        return toPage(result, this::response);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RideOfferResponse> findMine(
            MyScope scope, int page, int size
    ) {
        User user = users.getCurrentUser();

        Page<RideOffer> result;
        var pageable = pageRequest(page, size);

        if (scope == null) {
            result = offers.findByDriverId(user.getId(), pageable);
        } else if (scope == MyScope.ACTIVE) {
            result = offers.findActiveByDriver(
                    user.getId(),
                    EnumSet.of(
                            RideOfferStatus.PENDING,
                            RideOfferStatus.ACCEPTED
                    ),
                    EnumSet.of(
                            RideRequestStatus.OPEN,
                            RideRequestStatus.DRIVER_SELECTED
                    ),
                    OffsetDateTime.now(clock),
                    pageable
            );
        } else {
            result = offers.findHistoryByDriver(
                    user.getId(),
                    EnumSet.of(
                            RideOfferStatus.NOT_SELECTED,
                            RideOfferStatus.WITHDRAWN,
                            RideOfferStatus.CANCELLED,
                            RideOfferStatus.REJECTED
                    ),
                    EnumSet.of(
                            RideRequestStatus.CANCELLED,
                            RideRequestStatus.COMPLETED
                    ),
                    OffsetDateTime.now(clock),
                    pageable
            );
        }

        return toPage(result, this::response);
    }

    @Override
    @Transactional
    public RideOfferResponse findById(UUID id) {
        User user = users.getCurrentUser();
        RideOffer offer = loadForChange(id);

        if (!isParticipant(offer, user)) {
            throw notFound();
        }

        return response(offer);
    }

    @Override
    @Transactional
    public RideOfferResponse accept(UUID id) {
        User user = users.getCurrentUser();
        RideOffer offer = loadForChange(id);
        RideRequest ride = offer.getRideRequest();

        if (!ride.getPassenger().getId().equals(user.getId())) {
            throw forbidden();
        }

        if (offer.getStatus() == RideOfferStatus.ACCEPTED
                && ride.getStatus() == RideRequestStatus.DRIVER_SELECTED) {
            return response(offer);
        }

        restrictions.requireCanAct(user);

        if (ride.getStatus() == RideRequestStatus.DRIVER_SELECTED) {
            throw conflict("driver_already_selected");
        }

        if (ride.getStatus() != RideRequestStatus.OPEN
                || !ride.getDepartureAt().isAfter(OffsetDateTime.now(clock))
                || ride.getRemovedAt() != null) {
            throw conflict("publication_closed");
        }

        if (offer.getStatus() != RideOfferStatus.PENDING) {
            throw conflict("invalid_state");
        }

        restrictions.requireAvailable(offer.getDriver());

        Vehicle vehicle = vehicles.findUsableByOwnerIdForUpdate(offer.getDriver().getId());
        requireCapacity(vehicle, ride);
        offer.setVehicleSnapshot(VehicleSnapshot.from(vehicle));

        restrictions.requireDriverAvailable(offer.getDriver());
        offer.setStatus(RideOfferStatus.ACCEPTED);
        ride.setStatus(RideRequestStatus.DRIVER_SELECTED);

        List<RideOffer> pendingOffers =
                offers.findByRideRequestIdAndStatus(
                        ride.getId(), RideOfferStatus.PENDING
                );

        for (RideOffer other : pendingOffers) {
            if (!other.getId().equals(offer.getId())) {
                other.setStatus(RideOfferStatus.NOT_SELECTED);
                if (eventNotifications != null) eventNotifications.send(other.getDriver(), user,
                        NotificationType.OFFER_NOT_SELECTED, "RIDE_OFFER", other.getId(),
                        "/details.html?type=ride&id=" + ride.getId(), "other_selected");
            }
        }

        offers.flush();
        if (eventNotifications != null) eventNotifications.send(offer.getDriver(), user,
                NotificationType.OFFER_ACCEPTED, "RIDE_OFFER", offer.getId(),
                "/details.html?type=ride&id=" + ride.getId(), null);
        return response(offer);
    }

    @Override
    @Transactional
    public RideOfferResponse withdraw(UUID id) {
        User user = users.getCurrentUser();
        RideOffer offer = loadForChange(id);

        if (!offer.getDriver().getId().equals(user.getId())) {
            throw forbidden();
        }

        if (offer.getStatus() == RideOfferStatus.WITHDRAWN) {
            return response(offer);
        }

        if (offer.getStatus() != RideOfferStatus.PENDING) {
            throw conflict("invalid_state");
        }

        offer.setStatus(RideOfferStatus.WITHDRAWN);
        return response(offers.saveAndFlush(offer));
    }

    @Override
    @Transactional
    public RideOfferResponse reject(UUID id) {
        User user = users.getCurrentUser();
        RideOffer offer = loadForChange(id);
        RideRequest ride = offer.getRideRequest();

        if (!ride.getPassenger().getId().equals(user.getId())) {
            throw forbidden();
        }

        if (offer.getStatus() == RideOfferStatus.REJECTED) {
            return response(offer);
        }

        if (offer.getStatus() != RideOfferStatus.PENDING) {
            throw conflict("invalid_state");
        }

        if (ride.getStatus() != RideRequestStatus.OPEN
                || !ride.getDepartureAt().isAfter(OffsetDateTime.now(clock))
                || ride.getRemovedAt() != null) {
            throw conflict("publication_closed");
        }

        offer.setStatus(RideOfferStatus.REJECTED);
        offers.flush();
        if (eventNotifications != null) eventNotifications.send(offer.getDriver(), user,
                NotificationType.OFFER_REJECTED, "RIDE_OFFER", offer.getId(),
                "/details.html?type=ride&id=" + ride.getId(), null);
        return response(offer);
    }

    @Override
    @Transactional(readOnly = true)
    public TransportContactsResponse getContacts(UUID rideRequestId) {
        User user = users.getCurrentUser();

        RideRequest ride = requests.findWithPassengerById(rideRequestId)
                .orElseThrow(OfferMapper::notFound);

        List<RideOffer> acceptedOffers =
                offers.findByRideRequestIdAndStatus(
                        rideRequestId, RideOfferStatus.ACCEPTED
                );

        if (acceptedOffers.isEmpty()) {
            throw conflict("contacts_unavailable");
        }

        RideOffer accepted = acceptedOffers.get(0);

        boolean passenger = ride.getPassenger().getId().equals(user.getId());
        boolean selectedDriver = accepted.getDriver().getId().equals(user.getId());

        if (!passenger && !selectedDriver) {
            throw forbidden();
        }

        if (ride.getStatus() != RideRequestStatus.DRIVER_SELECTED
                && ride.getStatus() != RideRequestStatus.COMPLETED) {
            throw conflict("contacts_unavailable");
        }

        return toContacts(ride.getPassenger(), accepted.getDriver(), vehicleSnapshot(accepted))
                .withClientPreference(ride.getContactMethod(), ride.getTelegramContact());
    }

    private RideOffer loadForChange(UUID id) {
        UUID rideRequestId = offers.findRideRequestIdById(id)
                .orElseThrow(OfferMapper::notFound);

        RideRequest ride = requests.findByIdForUpdate(rideRequestId)
                .orElseThrow(OfferMapper::notFound);

        RideOffer offer = offers.findById(id)
                .orElseThrow(OfferMapper::notFound);

        offer.setRideRequest(ride);
        return offer;
    }

    private boolean isParticipant(RideOffer offer, User user) {
        return offer.getDriver().getId().equals(user.getId())
                || offer.getRideRequest().getPassenger().getId()
                .equals(user.getId());
    }

    private RideOfferResponse response(RideOffer offer) {
        PublicVehicleResponse publicVehicle = toPublicVehicle(vehicleSnapshot(offer));

        return new RideOfferResponse(
                offer.getId(),
                offer.getRideRequest().getId(),
                toSummary(offer.getDriver()),
                publicVehicle,
                offer.getPrice(),
                trimToNull(offer.getComment()),
                offer.getStatus(),
                toBishkek(offer.getCreatedAt()),
                toBishkek(offer.getUpdatedAt())
        );
    }

    private VehicleSnapshot vehicleSnapshot(RideOffer offer) {
        return offer.getVehicleSnapshot() != null ? offer.getVehicleSnapshot()
                : VehicleSnapshot.from(vehicles.findByOwnerId(offer.getDriver().getId()));
    }

    private static void requireCapacity(Vehicle vehicle, RideRequest ride) {
        if (vehicle.getPassengerCapacity() < ride.getPassengers()) {
            throw conflict("vehicle_capacity_insufficient");
        }
    }
}
