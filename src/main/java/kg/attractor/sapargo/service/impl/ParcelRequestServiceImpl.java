package kg.attractor.sapargo.service.impl;

import org.jspecify.annotations.Nullable;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.models.enums.NotificationType;
import org.springframework.beans.factory.annotation.Autowired;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ParcelCreateRequest;
import kg.attractor.sapargo.dto.ParcelRequestResponse;
import kg.attractor.sapargo.dto.PriceRequest;
import kg.attractor.sapargo.dto.TransportContactsResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.ParcelRequest;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.ParcelRequestStatus;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.repository.ParcelRequestRepository;
import kg.attractor.sapargo.service.TripService;
import kg.attractor.sapargo.service.ParcelRequestService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.ReviewService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.List;

import static kg.attractor.sapargo.service.impl.OfferMapper.conflict;
import static kg.attractor.sapargo.service.impl.OfferMapper.forbidden;
import static kg.attractor.sapargo.service.impl.OfferMapper.hasPhone;
import static kg.attractor.sapargo.service.impl.OfferMapper.money;
import static kg.attractor.sapargo.service.impl.OfferMapper.notFound;
import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toContacts;
import static kg.attractor.sapargo.service.impl.OfferMapper.toPage;

@Service
public class ParcelRequestServiceImpl implements ParcelRequestService {
    private final NotificationService eventNotifications;
    private final CancellationService cancellations;

    private static final Set<ParcelRequestStatus> WAITING =
            EnumSet.of(ParcelRequestStatus.WAITING_PRICE, ParcelRequestStatus.PRICE_OFFERED);
    private static final Set<ParcelRequestStatus> CONTACTS_ALLOWED =
            EnumSet.of(ParcelRequestStatus.CONFIRMED, ParcelRequestStatus.COMPLETED);

    private final ParcelRequestRepository parcelRequestRepository;
    private final TripService trips;
    private final UserService userService;
    private final ReviewService reviewService;
    private final RestrictionService restrictionService;
    private final Clock clock;

    @Autowired
    public ParcelRequestServiceImpl(ParcelRequestRepository parcelRequestRepository,
                                    TripService trips,
                                    UserService userService, ReviewService reviewService,
                                    RestrictionService restrictionService,
                                    @Nullable NotificationService eventNotifications,
                                    @Nullable CancellationService cancellations) {
        this(parcelRequestRepository, trips, userService, reviewService, restrictionService,
                Clock.systemUTC(), eventNotifications, cancellations);
    }

    ParcelRequestServiceImpl(ParcelRequestRepository parcelRequestRepository,
                             TripService trips,
                             UserService userService, ReviewService reviewService,
                             RestrictionService restrictionService, Clock clock,
                             @Nullable NotificationService eventNotifications,
                             @Nullable CancellationService cancellations) {
        this.eventNotifications = eventNotifications;
        this.cancellations = cancellations;
        this.parcelRequestRepository = parcelRequestRepository;
        this.trips = trips;
        this.userService = userService;
        this.reviewService = reviewService;
        this.restrictionService = restrictionService;
        this.clock = clock;
    }

    @Override
    @Transactional
    public ParcelRequestResponse create(UUID tripId, ParcelCreateRequest request) {
        User sender = userService.getCurrentUser();
        restrictionService.requireCanAct(sender);
        Trip trip = trips.lockEntity(tripId);

        if (isDriver(trip, sender)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "self_request");
        }
        if (!hasPhone(sender)) {
            throw conflict("phone_required");
        }
        if (!isOpen(trip) || trip.getRemovedAt() != null || trip.getVehicle().isRestricted()
                || restrictionService.isRestricted(trip.getDriver().getId())) {
            throw conflict("publication_closed");
        }
        if (!trip.isAllowsParcels()) {
            throw conflict("parcels_not_allowed");
        }

        ParcelRequest parcel = new ParcelRequest();
        parcel.setTrip(trip);
        parcel.setSender(sender);
        parcel.setDescription(request.description().trim());
        parcel.setSize(ItemSizes.read(request.size()));
        parcel.setRecipient(DeliveryRecipients.create(sender, request.recipient()));
        parcel.setStatus(ParcelRequestStatus.WAITING_PRICE);
        ParcelRequestResponse result = response(parcelRequestRepository.saveAndFlush(parcel));
        if (eventNotifications != null) eventNotifications.send(trip.getDriver(), sender,
                NotificationType.REQUEST_RECEIVED, "PARCEL_REQUEST", parcel.getId(),
                "/details.html?type=trip&id=" + trip.getId(), null);
        return result;
    }

    @Override
    @Transactional
    public PageResponse<ParcelRequestResponse> findByTrip(UUID tripId, int page, int size) {
        User user = userService.getCurrentUser();
        Trip trip = trips.findEntity(tripId);
        if (!isDriver(trip, user)) {
            throw forbidden();
        }
        Page<ParcelRequest> result = parcelRequestRepository.findByTrip_Id(tripId, pageRequest(page, size));
        var states = reviewService.parcelStates(result.getContent(), user);
        return toPage(result, parcel -> OfferMapper.toResponse(parcel, states.get(parcel.getId())));
    }

    @Override
    @Transactional
    public PageResponse<ParcelRequestResponse> findMine(MyScope scope, int page, int size) {
        User user = userService.getCurrentUser();
        Pageable pageable = pageRequest(page, size);
        Page<ParcelRequest> result;
        if (scope == null) {
            result = parcelRequestRepository.findBySender_Id(user.getId(), pageable);
        } else {
            List<ParcelRequestStatus> statuses = scope == MyScope.ACTIVE
                    ? List.of(ParcelRequestStatus.WAITING_PRICE, ParcelRequestStatus.PRICE_OFFERED,
                    ParcelRequestStatus.CONFIRMED)
                    : List.of(ParcelRequestStatus.COMPLETED, ParcelRequestStatus.CANCELLED,
                    ParcelRequestStatus.REJECTED, ParcelRequestStatus.CLOSED);
            result = parcelRequestRepository.findBySender_IdAndStatusIn(user.getId(), statuses, pageable);
        }
        var states = reviewService.parcelStates(result.getContent(), user);
        return toPage(result, parcel -> OfferMapper.toResponse(parcel, states.get(parcel.getId())));
    }

    @Override
    @Transactional
    public ParcelRequestResponse findById(UUID id) {
        User user = userService.getCurrentUser();
        ParcelRequest parcel = loadForChange(id, user);
        if (!isParticipant(parcel, user)) {
            throw notFound();
        }
        closeIfExpired(parcel);
        parcelRequestRepository.flush();
        return response(parcel);
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public ParcelRequestResponse quote(UUID id, PriceRequest request) {
        User user = userService.getCurrentUser();
        ParcelRequest parcel = loadForChange(id, user);
        if (!isDriver(parcel.getTrip(), user)) {
            throw forbidden();
        }
        restrictionService.requireCanAct(user);
        ensureStillOpen(parcel);
        if (parcel.getTrip().getRemovedAt() != null) {
            throw conflict("publication_closed");
        }
        if (parcel.getTrip().getVehicle().isRestricted()) throw conflict("vehicle_restricted");
        if (parcel.getStatus() != ParcelRequestStatus.WAITING_PRICE) {
            throw conflict("invalid_state");
        }

        restrictionService.requireDriverAvailable(user);
        request.requireValidPrices();
        parcel.setPrice(money(request.price()));
        parcel.setStatus(ParcelRequestStatus.PRICE_OFFERED);
        ParcelRequestResponse result = save(parcel);
        if (eventNotifications != null) eventNotifications.send(parcel.getSender(), user,
                NotificationType.PRICE_OFFERED, "PARCEL_REQUEST", parcel.getId(),
                "/details.html?type=trip&id=" + parcel.getTrip().getId(), null);
        return result;
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public ParcelRequestResponse accept(UUID id) {
        User user = userService.getCurrentUser();
        ParcelRequest parcel = loadForChange(id, user);
        if (!isSender(parcel, user)) {
            throw forbidden();
        }
        if (parcel.getStatus() == ParcelRequestStatus.CONFIRMED) {
            return response(parcel);
        }
        restrictionService.requireCanAct(user);
        ensureStillOpen(parcel);
        if (parcel.getTrip().getRemovedAt() != null) {
            throw conflict("publication_closed");
        }
        if (parcel.getTrip().getVehicle().isRestricted()) throw conflict("vehicle_restricted");
        if (parcel.getStatus() != ParcelRequestStatus.PRICE_OFFERED) {
            throw conflict("invalid_state");
        }
        restrictionService.requireAvailable(parcel.getTrip().getDriver());

        restrictionService.requireDriverAvailable(parcel.getTrip().getDriver());
        parcel.setStatus(ParcelRequestStatus.CONFIRMED);
        ParcelRequestResponse result = save(parcel);
        if (eventNotifications != null) eventNotifications.send(parcel.getTrip().getDriver(), user,
                NotificationType.REQUEST_ACCEPTED, "PARCEL_REQUEST", parcel.getId(),
                "/details.html?type=trip&id=" + parcel.getTrip().getId(), null);
        return result;
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public ParcelRequestResponse reject(UUID id) {
        User user = userService.getCurrentUser();
        ParcelRequest parcel = loadForChange(id, user);
        if (parcel.getStatus() == ParcelRequestStatus.REJECTED) {
            return response(parcel);
        }
        ensureStillOpen(parcel);

        boolean driverBeforePrice = isDriver(parcel.getTrip(), user)
                && parcel.getStatus() == ParcelRequestStatus.WAITING_PRICE;
        boolean senderAfterPrice = isSender(parcel, user)
                && parcel.getStatus() == ParcelRequestStatus.PRICE_OFFERED;
        if (!driverBeforePrice && !senderAfterPrice) {
            throw conflict("invalid_state");
        }

        parcel.setStatus(ParcelRequestStatus.REJECTED);
        ParcelRequestResponse result = save(parcel);
        if (eventNotifications != null) eventNotifications.send(driverBeforePrice ? parcel.getSender() : parcel.getTrip().getDriver(),
                user, NotificationType.REQUEST_REJECTED, "PARCEL_REQUEST", parcel.getId(),
                "/details.html?type=trip&id=" + parcel.getTrip().getId(), null);
        return result;
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public ParcelRequestResponse cancel(UUID id) {
        User user = userService.getCurrentUser();
        ParcelRequest parcel = loadForChange(id, user);
        if (parcel.getStatus() == ParcelRequestStatus.CANCELLED) {
            return response(parcel);
        }
        ensureStillOpen(parcel);

        boolean senderCancels = isSender(parcel, user)
                && (WAITING.contains(parcel.getStatus()) || parcel.getStatus() == ParcelRequestStatus.CONFIRMED);
        boolean driverCancels = isDriver(parcel.getTrip(), user)
                && parcel.getStatus() == ParcelRequestStatus.CONFIRMED;
        if (!senderCancels && !driverCancels) {
            throw conflict("invalid_state");
        }

        boolean accepted = parcel.getStatus() == ParcelRequestStatus.CONFIRMED;
        parcel.setStatus(ParcelRequestStatus.CANCELLED);
        ParcelRequestResponse result = save(parcel);
        if (accepted && cancellations != null) cancellations.recordUser(OrderType.PARCEL, parcel.getId(), user,
                isSender(parcel, user) ? RoleName.CLIENT : RoleName.DRIVER, CancellationService.PARTICIPANT_CANCELLED);
        if (accepted && eventNotifications != null) eventNotifications.send(isSender(parcel, user)
                        ? parcel.getTrip().getDriver() : parcel.getSender(), user,
                NotificationType.ORDER_CANCELLED, "PARCEL_REQUEST", parcel.getId(),
                "/details.html?type=trip&id=" + parcel.getTrip().getId(), null);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public TransportContactsResponse getContacts(UUID id) {
        User user = userService.getCurrentUser();
        ParcelRequest parcel = parcelRequestRepository.findById(id).orElseThrow(OfferMapper::notFound);
        if (!isParticipant(parcel, user)) {
            throw notFound();
        }
        if (!CONTACTS_ALLOWED.contains(parcel.getStatus())) {
            throw conflict("contacts_unavailable");
        }
        Trip trip = parcel.getTrip();
        return toContacts(parcel.getSender(), trip.getDriver(), trip.getVehicle(), trip.getVehicleSnapshot())
                .withDriverPreference(trip.getContactMethod(), trip.getTelegramContact());
    }

    private ParcelRequestResponse response(ParcelRequest parcel) {
        var state = reviewService.parcelStates(List.of(parcel), userService.getCurrentUser()).get(parcel.getId());
        return OfferMapper.toResponse(parcel, state);
    }

    private ParcelRequest loadForChange(UUID id, User user) {
        UUID tripId = parcelRequestRepository.findTripIdById(id).orElseThrow(OfferMapper::notFound);
        trips.lockEntity(tripId);
        ParcelRequest parcel = parcelRequestRepository.findById(id).orElseThrow(OfferMapper::notFound);
        if (!isParticipant(parcel, user)) {
            throw notFound();
        }
        return parcel;
    }

    private ParcelRequestResponse save(ParcelRequest parcel) {
        return response(parcelRequestRepository.saveAndFlush(parcel));
    }

    private void ensureStillOpen(ParcelRequest parcel) {
        closeIfExpired(parcel);
        parcelRequestRepository.flush();
        boolean closed = parcel.getStatus() == ParcelRequestStatus.CLOSED;
        boolean waitingOnClosedTrip = WAITING.contains(parcel.getStatus()) && !isOpen(parcel.getTrip());
        if (closed || waitingOnClosedTrip) {
            throw conflict("publication_closed");
        }
    }

    private void closeIfExpired(ParcelRequest parcel) {
        if (WAITING.contains(parcel.getStatus()) && !isBeforeDeparture(parcel.getTrip())) {
            parcel.setStatus(ParcelRequestStatus.CLOSED);
            if (eventNotifications != null) eventNotifications.send(parcel.getSender(), null,
                    NotificationType.REQUEST_CLOSED, "PARCEL_REQUEST", parcel.getId(),
                    "/details.html?type=trip&id=" + parcel.getTrip().getId(), "expired");
        }
    }

    private boolean isOpen(Trip trip) {
        return trip.getStatus() == TripStatus.PUBLISHED && isBeforeDeparture(trip);
    }

    private boolean isBeforeDeparture(Trip trip) {
        return trip.getDepartureAt().isAfter(OffsetDateTime.now(clock));
    }

    private static boolean isDriver(Trip trip, User user) {
        return trip.getDriver().getId().equals(user.getId());
    }

    private static boolean isSender(ParcelRequest parcel, User user) {
        return parcel.getSender().getId().equals(user.getId());
    }

    private static boolean isParticipant(ParcelRequest parcel, User user) {
        return isSender(parcel, user) || isDriver(parcel.getTrip(), user);
    }
}