package kg.attractor.sapargo.service.impl;

import org.jspecify.annotations.Nullable;
import kg.attractor.sapargo.models.enums.CatalogUsage;
import kg.attractor.sapargo.models.enums.CatalogKind;
import kg.attractor.sapargo.service.CatalogService;
import kg.attractor.sapargo.service.DateLimit;
import kg.attractor.sapargo.models.enums.RoleName;
import java.math.BigDecimal;

import kg.attractor.sapargo.service.DriverBalanceService;
import kg.attractor.sapargo.models.enums.OrderType;

import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.models.enums.NotificationType;
import org.springframework.beans.factory.annotation.Autowired;
import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.LocationResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.RideRequestCreateRequest;
import kg.attractor.sapargo.dto.RideRequestResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.RideRequest;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import kg.attractor.sapargo.models.enums.RideSort;
import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.validation.TelegramContacts;
import kg.attractor.sapargo.repository.RideRequestRepository;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.RideRequestService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import kg.attractor.sapargo.repository.RideOfferRepository;
import kg.attractor.sapargo.models.RideOffer;
import kg.attractor.sapargo.models.enums.RideOfferStatus;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.BISHKEK;
import static kg.attractor.sapargo.service.impl.OfferMapper.conflict;
import static kg.attractor.sapargo.service.impl.OfferMapper.forbidden;
import static kg.attractor.sapargo.service.impl.OfferMapper.hasPhone;
import static kg.attractor.sapargo.service.impl.OfferMapper.money;
import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.toPage;
import static kg.attractor.sapargo.service.impl.OfferMapper.toSummary;
import static kg.attractor.sapargo.service.impl.OfferMapper.trimToNull;

@Service
@Transactional(readOnly = true)
public class RideRequestServiceImpl implements RideRequestService {
    private final NotificationService eventNotifications;
    private final CancellationService cancellations;

    private static final int MAX_KEY_LENGTH = 100;

    private final RideRequestRepository rideRequests;
    private final RideOfferRepository rideOffers;
    private final UserService users;
    private final DriverBalanceService balances;
    private final RestrictionService restrictions;
    private final Clock clock;
    private final CatalogService catalog;

    @Autowired
    public RideRequestServiceImpl(RideRequestRepository rideRequests,RideOfferRepository rideOffers, UserService users,
                                  RestrictionService restrictions, DriverBalanceService balances,
                                  CatalogService catalog,
                                  @Nullable NotificationService eventNotifications,
                                  @Nullable CancellationService cancellations) {
        this(rideRequests,rideOffers, users, restrictions, balances, Clock.systemUTC(), catalog, eventNotifications, cancellations);
    }

    RideRequestServiceImpl(RideRequestRepository rideRequests,RideOfferRepository rideOffers, UserService users,
                           RestrictionService restrictions, DriverBalanceService balances, Clock clock,
                           CatalogService catalog,
                           @Nullable NotificationService eventNotifications,
                           @Nullable CancellationService cancellations) {
        this.eventNotifications = eventNotifications;
        this.cancellations = cancellations;
        this.rideRequests = rideRequests;
        this.rideOffers = rideOffers;
        this.users = users;
        this.balances = balances;
        this.restrictions = restrictions;
        this.clock = clock;
        this.catalog = catalog;
    }

    @Override
    @Transactional
    public RideRequestResponse create(RideRequestCreateRequest request) {
        User passenger = users.getCurrentUser();
        restrictions.requireCanAct(passenger);
        if (!hasPhone(passenger)) throw conflict("phone_required");
        RideRequest ride = new RideRequest();
        ride.setPassenger(passenger);
        fill(ride, request);
        ride.setStatus(RideRequestStatus.OPEN);
        return response(rideRequests.saveAndFlush(ride));
    }

    @Override
    @Transactional
    public RideRequestResponse update(UUID id, RideRequestCreateRequest request) {
        User passenger = users.getCurrentUser();
        RideRequest ride = rideRequests.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (!ride.getPassenger().getId().equals(passenger.getId())) throw forbidden();
        restrictions.requireCanAct(passenger);
        if (ride.getStatus() == RideRequestStatus.DRIVER_SELECTED) throw conflict("publication_locked");
        if (!isActive(ride)) throw conflict("publication_closed");
        fill(ride, request);
        return response(rideRequests.saveAndFlush(ride));
    }

    private void fill(RideRequest ride, RideRequestCreateRequest request) {
        OffsetDateTime departureAt = request.departureAt();
        if (!departureAt.getOffset().equals(ZoneOffset.ofHours(6))) throw invalid("departureAt", "invalid");
        if (!departureAt.isAfter(now())) throw invalid("departureAt", "must_be_future");
        DateLimit.check("departureAt", departureAt, now());
        RoutePoints.requireDifferent(request.from(), request.to());
        ride.setFrom(location(request.from()));
        ride.setTo(location(request.to()));
        ride.setDepartureAt(departureAt);
        ride.setPassengers(request.passengers());
        ride.setBaggage(request.baggage());
        String vehicleType = request.vehicleType() == null || request.vehicleType().isBlank() ? null
                : request.vehicleType().trim();
        if (vehicleType != null && !vehicleType.equals(ride.getVehicleType())) {
            catalog.requireApplicable(CatalogKind.VEHICLE_TYPE, vehicleType, CatalogUsage.PASSENGER, "vehicleType");
        }
        if (request.passengers() > catalog.maxPassengers(vehicleType)) {
            throw invalid("passengers", "out_of_range");
        }
        ride.setVehicleType(vehicleType);
        request.requireValidPrices();
        ride.setDesiredPrice(request.desiredPrice());
        ride.setComment(trimToNull(request.comment()));
        String savedTelegram = ride.getTelegramContact();
        ride.setContactMethod(request.contactMethod());
        ride.setTelegramContact(null);
        if (request.contactMethod() == ContactMethod.TELEGRAM) {
            String contact = request.telegramContact() != null ? request.telegramContact()
                    : savedTelegram != null ? savedTelegram : ride.getPassenger().getPhone();
            ride.setTelegramContact(TelegramContacts.normalize(contact));
        }
    }

    @Override
    public PageResponse<RideRequestResponse> search(String fromLocalityKey, String toLocalityKey, LocalDate date,
                                                    int page, int size) {
        return search(fromLocalityKey, toLocalityKey, date, null, null, null, page, size);
    }

    @Override
    public PageResponse<RideRequestResponse> search(String fromLocalityKey, String toLocalityKey, LocalDate date,
                                                    Integer minSeats, BigDecimal maxPrice, String vehicleType, int page, int size) {
        return search(fromLocalityKey, toLocalityKey, date, minSeats, maxPrice, vehicleType, null, page, size);
    }

    @Override
    public PageResponse<RideRequestResponse> search(String fromLocalityKey, String toLocalityKey, LocalDate date,
                                                    Integer minSeats, BigDecimal maxPrice, String vehicleType,
                                                    RideSort sort, int page, int size) {
        pageRequest(page, size);
        String fromKey = key(fromLocalityKey);
        String toKey = key(toLocalityKey);
        OffsetDateTime now = now();
        DateLimit.check("date", date, now);
        OffsetDateTime dateFrom = date == null ? now : date.atStartOfDay(BISHKEK).toOffsetDateTime();
        Pageable pageable = PageRequest.of(page, size, searchOrder(sort));
        return toPage(rideRequests.search(RideRequestStatus.OPEN, now, fromKey, toKey, date != null,
                dateFrom, dateFrom.plusDays(1), minSeats, maxPrice, vehicleType, pageable), this::response);
    }

    static Sort searchOrder(RideSort sort) {
        return switch (sort == null ? RideSort.DEPARTURE : sort) {
            case DEPARTURE -> Sort.by(Sort.Order.desc("boosted"), Sort.Order.asc("departureAt"), Sort.Order.asc("id"));
            case PUBLISHED -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"));
            case PASSENGERS_DESC -> Sort.by(Sort.Order.desc("passengers"), Sort.Order.asc("departureAt"), Sort.Order.asc("id"));
            case PASSENGERS_ASC -> Sort.by(Sort.Order.asc("passengers"), Sort.Order.asc("departureAt"), Sort.Order.asc("id"));
        };
    }

    @Override
    public RideRequestResponse findById(UUID id) {
        return response(rideRequests.findWithPassengerById(id).orElseThrow(OfferMapper::notFound));
    }

    @Override
    public PageResponse<RideRequestResponse> findMine(int page, int size) {
        User passenger = users.getCurrentUser();
        return toPage(rideRequests.findByPassenger_Id(passenger.getId(), pageRequest(page, size)), this::response);
    }


    @Override
    @Transactional
    public RideRequestResponse cancel(UUID id) {
        User user = users.getCurrentUser();
        RideRequest ride = rideRequests.findByIdForUpdate(id)
                .orElseThrow(OfferMapper::notFound);

        boolean passenger = ride.getPassenger().getId().equals(user.getId());

        if (ride.getStatus() == RideRequestStatus.CANCELLED && passenger) {
            return response(ride);
        }

        RideOffer acceptedOffer = rideOffers
                .findByRideRequestIdAndStatus(ride.getId(), RideOfferStatus.ACCEPTED)
                .stream()
                .findFirst()
                .orElse(null);

        boolean selectedDriver = acceptedOffer != null
                && acceptedOffer.getDriver().getId().equals(user.getId());

        if (!passenger && !selectedDriver) {
            boolean previouslySelectedDriver = rideOffers
                    .findByRideRequestIdAndStatus(ride.getId(), RideOfferStatus.CANCELLED)
                    .stream()
                    .anyMatch(offer -> offer.getDriver().getId().equals(user.getId()));
            if (previouslySelectedDriver) {
                return response(ride);
            }
            throw forbidden();
        }

        if (selectedDriver && ride.getStatus() == RideRequestStatus.DRIVER_SELECTED) {
            return returnToSearch(ride, acceptedOffer, user);
        }

        if (ride.getStatus() == RideRequestStatus.COMPLETED) {
            throw conflict("invalid_state");
        }


        if (ride.getStatus() == RideRequestStatus.OPEN
                && !ride.getDepartureAt().isAfter(now())) {
            throw conflict("publication_closed");
        }

        if (ride.getStatus() != RideRequestStatus.OPEN
                && ride.getStatus() != RideRequestStatus.DRIVER_SELECTED) {
            throw conflict("publication_closed");
        }

        if (acceptedOffer != null) {
            acceptedOffer.setStatus(RideOfferStatus.CANCELLED);
            rideOffers.save(acceptedOffer);
            if (cancellations != null) cancellations.recordUser(OrderType.RIDE, ride.getId(), user,
                    passenger ? RoleName.CLIENT : RoleName.DRIVER, CancellationService.PARTICIPANT_CANCELLED);
            if (eventNotifications != null) eventNotifications.send(
                    passenger ? acceptedOffer.getDriver() : ride.getPassenger(), user,
                    NotificationType.ORDER_CANCELLED, "RIDE_OFFER", acceptedOffer.getId(),
                    "/details.html?type=ride&id=" + ride.getId(), null);
        }

        for (RideOffer pendingOffer : rideOffers.findByRideRequestIdAndStatus(
                ride.getId(), RideOfferStatus.PENDING)) {
            pendingOffer.setStatus(RideOfferStatus.NOT_SELECTED);
            rideOffers.save(pendingOffer);
            if (eventNotifications != null) eventNotifications.send(pendingOffer.getDriver(), user,
                    NotificationType.OFFER_NOT_SELECTED, "RIDE_OFFER", pendingOffer.getId(),
                    "/details.html?type=ride&id=" + ride.getId(), "listing_withdrawn");
        }

        ride.setStatus(RideRequestStatus.CANCELLED);
        return response(rideRequests.saveAndFlush(ride));
    }

    private RideRequestResponse returnToSearch(RideRequest ride, RideOffer acceptedOffer, User driver) {
        acceptedOffer.setStatus(RideOfferStatus.CANCELLED);
        rideOffers.save(acceptedOffer);
        if (cancellations != null) cancellations.recordUser(OrderType.RIDE, ride.getId(), driver,
                RoleName.DRIVER, CancellationService.PARTICIPANT_CANCELLED);
        boolean actual = ride.getDepartureAt().isAfter(now()) && ride.getRemovedAt() == null;
        ride.setStatus(RideRequestStatus.OPEN);
        RideRequestResponse result = response(rideRequests.saveAndFlush(ride));
        if (eventNotifications != null) eventNotifications.send(ride.getPassenger(), driver,
                NotificationType.ORDER_CANCELLED, "RIDE_OFFER", acceptedOffer.getId(),
                "/details.html?type=ride&id=" + ride.getId(), actual ? "returned_to_search" : "repost_needed");
        return result;
    }

    @Transactional
    @Override
    public RideRequestResponse complete(UUID id) {
        User user = users.getCurrentUser();
        RideRequest ride = rideRequests.findByIdForUpdate(id)
                .orElseThrow(OfferMapper::notFound);

        RideOffer acceptedOffer = rideOffers
                .findByRideRequestIdAndStatus(ride.getId(), RideOfferStatus.ACCEPTED)
                .stream()
                .findFirst()
                .orElse(null);

        if (acceptedOffer == null
                || !acceptedOffer.getDriver().getId().equals(user.getId())) {
            throw forbidden();
        }

        if (ride.getStatus() == RideRequestStatus.COMPLETED) {
            return response(ride);
        }

        if (ride.getStatus() != RideRequestStatus.DRIVER_SELECTED) {
            throw conflict("invalid_state");
        }
        OfferMapper.requireDeparted(ride.getDepartureAt(), now());

        balances.charge(user, OrderType.RIDE, ride.getId(),
                balances.vehicleType(acceptedOffer.getVehicleSnapshot(), acceptedOffer.getDriver().getVehicle()),
                acceptedOffer.getPrice().multiply(BigDecimal.valueOf(ride.getPassengers())),
                "/details.html?type=ride&id=" + ride.getId());
        ride.setStatus(RideRequestStatus.COMPLETED);
        RideRequestResponse result = response(rideRequests.saveAndFlush(ride));
        if (eventNotifications != null) eventNotifications.send(ride.getPassenger(), user,
                NotificationType.ORDER_COMPLETED, "RIDE_REQUEST", ride.getId(),
                "/details.html?type=ride&id=" + ride.getId(), null);
        return result;
    }


    private RideRequestResponse response(RideRequest ride) {
        return new RideRequestResponse(ride.getId(), ride.getPublicId(), toSummary(ride.getPassenger()), location(ride.getFrom()),
                location(ride.getTo()), toBishkek(ride.getDepartureAt()), ride.getPassengers(), ride.isBaggage(),
                ride.getDesiredPrice() == null ? null : money(ride.getDesiredPrice()), ride.getComment(),
                ride.getContactMethod(), ride.getStatus(), isActive(ride),
                toBishkek(ride.getCreatedAt()), toBishkek(ride.getUpdatedAt()), ride.getVehicleType());
    }

    @Override
    public String getTelegramContact(UUID id) {
        RideRequest ride = rideRequests.findWithPassengerById(id).orElseThrow(OfferMapper::notFound);
        requireTelegramOwner(ride, users.getCurrentUser());
        return ride.getTelegramContact() == null ? ride.getPassenger().getPhone() : ride.getTelegramContact();
    }

    @Override
    @Transactional
    public String updateTelegramContact(UUID id, String contact) {
        User owner = users.getCurrentUser();
        RideRequest ride = rideRequests.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        requireTelegramOwner(ride, owner);
        restrictions.requireCanAct(owner);
        if (!isActive(ride)) throw conflict("publication_closed");
        ride.setTelegramContact(TelegramContacts.normalize(contact));
        return ride.getTelegramContact();
    }

    private static void requireTelegramOwner(RideRequest ride, User owner) {
        if (!ride.getPassenger().getId().equals(owner.getId()) || ride.getContactMethod() != ContactMethod.TELEGRAM)
            throw OfferMapper.notFound();
    }

    private boolean isActive(RideRequest ride) {
        return ride.getStatus() == RideRequestStatus.OPEN && ride.getDepartureAt().isAfter(now())
                && ride.getRemovedAt() == null;
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    private static String key(String value) {
        String key = trimToNull(value);
        if (key != null && key.length() > MAX_KEY_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        return key;
    }

    private static Location location(LocationRequest request) {
        Location location = new Location();
        location.setLabel(request.label().trim());
        location.setLatitude(request.latitude());
        location.setLongitude(request.longitude());
        location.setLocalityKey(request.localityKey().trim());
        location.setLocalityName(request.localityName().trim());
        return location;
    }

    private static LocationResponse location(Location value) {
        return new LocationResponse(value.getLabel(), value.getLatitude(), value.getLongitude(),
                value.getLocalityKey(), value.getLocalityName());
    }

    private static ApiException invalid(String field, String code) {
        return new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of(field, code));
    }
}