package kg.attractor.sapargo.service.impl;

import org.jspecify.annotations.Nullable;
import kg.attractor.sapargo.validation.PriceRules;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.models.enums.NotificationType;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.TripService;
import kg.attractor.sapargo.service.*;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import static kg.attractor.sapargo.service.impl.OfferMapper.*;

@Service
public class PassengerRequestServiceImpl implements PassengerRequestService {
    private final NotificationService eventNotifications;
    private final CancellationService cancellations;

    private final PassengerRequestRepository passengerRequestRepository;
    private final TripService trips;
    private final UserService userService;
    private final ReviewService reviewService;
    private final RestrictionService restrictionService;

    public PassengerRequestServiceImpl(PassengerRequestRepository passengerRequestRepository,
                                       TripService trips, UserService userService, ReviewService reviewService,
                                       RestrictionService restrictionService,
                                       @Nullable NotificationService eventNotifications,
                                       @Nullable CancellationService cancellations) {
        this.eventNotifications = eventNotifications;
        this.cancellations = cancellations;
        this.passengerRequestRepository = passengerRequestRepository;
        this.trips = trips;
        this.userService = userService;
        this.reviewService = reviewService;
        this.restrictionService = restrictionService;
    }

    @Override
    @Transactional
    public PassengerRequestResponse create(UUID tripId) {
        User passenger = userService.getCurrentUser();
        if (passenger.getRoles().stream().noneMatch(r -> r.getRoleName() == RoleName.CLIENT)) {
            throw forbidden();
        }
        restrictionService.requireCanAct(passenger);
        if (!hasPhone(passenger)) throw conflict("phone_required");
        Trip trip = trips.lockEntity(tripId);
        if (isDriver(trip, passenger)) throw new ApiException(HttpStatus.FORBIDDEN, "self_request");
        ensureOpen(trip);
        ensureListed(trip);
        if (passengerRequestRepository.existsByTrip_IdAndPassenger_IdAndStatusIn(tripId, passenger.getId(),
                List.of(PassengerRequestStatus.PENDING, PassengerRequestStatus.CONFIRMED))) {
            throw conflict("duplicate_request");
        }
        ensureSeat(trip);
        PassengerRequest request = new PassengerRequest();
        request.setTrip(trip);
        request.setPassenger(passenger);
        request.setStatus(PassengerRequestStatus.PENDING);
        PassengerRequestResponse result = save(request);
        if (eventNotifications != null) eventNotifications.send(trip.getDriver(), passenger,
                NotificationType.REQUEST_RECEIVED, "PASSENGER_REQUEST", request.getId(),
                "/details.html?type=trip&id=" + trip.getId(), null);
        return result;
    }

    @Override
    @Transactional
    public PageResponse<PassengerRequestResponse> findByTrip(UUID tripId, int page, int size) {
        User user = userService.getCurrentUser();
        Trip trip = trips.findEntity(tripId);
        if (!isDriver(trip, user)) throw forbidden();
        return responses(passengerRequestRepository.findByTrip_Id(tripId, pageRequest(page, size)), user);
    }

    @Override
    @Transactional
    public PageResponse<PassengerRequestResponse> findMine(MyScope scope, int page, int size) {
        User user = userService.getCurrentUser();
        Pageable pageable = pageRequest(page, size);
        for (PassengerRequest pending : passengerRequestRepository.findByPassenger_IdAndStatusIn(
                user.getId(), List.of(PassengerRequestStatus.PENDING), Pageable.unpaged()).getContent()) {
            expire(pending);
        }
        if (scope == null) {
            return responses(passengerRequestRepository.findByPassenger_Id(user.getId(), pageable), user);
        }
        List<PassengerRequestStatus> statuses = scope == MyScope.ACTIVE
                ? List.of(PassengerRequestStatus.PENDING, PassengerRequestStatus.CONFIRMED)
                : List.of(PassengerRequestStatus.COMPLETED, PassengerRequestStatus.CANCELLED,
                PassengerRequestStatus.REJECTED, PassengerRequestStatus.CLOSED);
        return responses(passengerRequestRepository.findByPassenger_IdAndStatusIn(user.getId(), statuses, pageable),
                user);
    }

    @Override
    @Transactional
    public PassengerRequestResponse findById(UUID id) {
        User user = userService.getCurrentUser();
        PassengerRequest request = loadForChange(id, user);
        expire(request);
        return save(request);
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public PassengerRequestResponse confirm(UUID id) {
        return confirm(id, null);
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public PassengerRequestResponse confirm(UUID id, BigDecimal agreedPrice) {
        User user = userService.getCurrentUser();
        PassengerRequest request = loadForChange(id, user);
        if (!isDriver(request.getTrip(), user)) throw forbidden();
        if (request.getStatus() == PassengerRequestStatus.CONFIRMED) return response(request);
        restrictionService.requireCanAct(user);
        expire(request);
        ensureOpen(request.getTrip());
        if (request.getTrip().getRemovedAt() != null) throw conflict("publication_closed");
        if (request.getTrip().getVehicle().isRestricted()) throw conflict("vehicle_restricted");
        if (request.getStatus() != PassengerRequestStatus.PENDING) throw conflict("invalid_state");
        restrictionService.requireAvailable(request.getPassenger());
        ensureSeat(request.getTrip());
        BigDecimal published = request.getTrip().getPricePerPassenger();
        BigDecimal price = published == null
                ? PriceRules.agreedPrice(agreedPrice, PriceRules.PASSENGER_OR_PARCEL)
                : money(published);
        restrictionService.requireDriverAvailable(user);
        request.setAgreedPrice(price);
        request.setStatus(PassengerRequestStatus.CONFIRMED);
        PassengerRequestResponse result = save(request);
        if (eventNotifications != null) eventNotifications.send(request.getPassenger(), user,
                NotificationType.REQUEST_ACCEPTED, "PASSENGER_REQUEST", request.getId(),
                "/details.html?type=trip&id=" + request.getTrip().getId(), null);
        return result;
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public PassengerRequestResponse reject(UUID id) {
        User user = userService.getCurrentUser();
        PassengerRequest request = loadForChange(id, user);
        if (!isDriver(request.getTrip(), user)) throw forbidden();
        if (request.getStatus() == PassengerRequestStatus.REJECTED) return response(request);
        expire(request);
        ensureOpen(request.getTrip());
        if (request.getStatus() != PassengerRequestStatus.PENDING) throw conflict("invalid_state");
        request.setStatus(PassengerRequestStatus.REJECTED);
        PassengerRequestResponse result = save(request);
        if (eventNotifications != null) eventNotifications.send(request.getPassenger(), user,
                NotificationType.REQUEST_REJECTED, "PASSENGER_REQUEST", request.getId(),
                "/details.html?type=trip&id=" + request.getTrip().getId(), null);
        return result;
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public PassengerRequestResponse cancel(UUID id) {
        PassengerRequest request = loadForChange(id, userService.getCurrentUser());
        if (request.getStatus() == PassengerRequestStatus.CANCELLED) return response(request);
        expire(request);
        if (request.getStatus() != PassengerRequestStatus.PENDING
                && request.getStatus() != PassengerRequestStatus.CONFIRMED) throw conflict("invalid_state");
        if (request.getTrip().getStatus() != TripStatus.PUBLISHED) throw conflict("publication_closed");
        PassengerRequestStatus oldStatus = request.getStatus();
        request.setStatus(PassengerRequestStatus.CANCELLED);
        PassengerRequestResponse result = save(request);
        if (oldStatus == PassengerRequestStatus.CONFIRMED && cancellations != null) {
            User actor = userService.getCurrentUser();
            cancellations.recordUser(OrderType.PASSENGER, request.getId(), actor,
                    request.getPassenger().getId().equals(actor.getId()) ? RoleName.CLIENT : RoleName.DRIVER,
                    CancellationService.PARTICIPANT_CANCELLED);
        }
        if (oldStatus == PassengerRequestStatus.CONFIRMED && eventNotifications != null)
            eventNotifications.send(request.getPassenger().getId().equals(userService.getCurrentUser().getId())
                            ? request.getTrip().getDriver() : request.getPassenger(),
                    userService.getCurrentUser(), NotificationType.ORDER_CANCELLED, "PASSENGER_REQUEST",
                    request.getId(), "/details.html?type=trip&id=" + request.getTrip().getId(), null);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public TransportContactsResponse getContacts(UUID id) {
        PassengerRequest request = passengerRequestRepository.findById(id).orElseThrow(OfferMapper::notFound);
        checkParticipant(request, userService.getCurrentUser());
        if (request.getStatus() != PassengerRequestStatus.CONFIRMED
                && request.getStatus() != PassengerRequestStatus.COMPLETED) throw conflict("contacts_unavailable");
        Trip trip = request.getTrip();
        return toContacts(request.getPassenger(), trip.getDriver(), trip.getVehicle(), trip.getVehicleSnapshot())
                .withDriverPreference(trip.getContactMethod(), trip.getTelegramContact());
    }

    private PassengerRequest loadForChange(UUID id, User user) {
        UUID tripId = passengerRequestRepository.findTripIdById(id).orElseThrow(OfferMapper::notFound);
        trips.lockEntity(tripId);
        PassengerRequest request = passengerRequestRepository.findById(id).orElseThrow(OfferMapper::notFound);
        checkParticipant(request, user);
        return request;
    }

    private void checkParticipant(PassengerRequest request, User user) {
        if (!request.getPassenger().getId().equals(user.getId()) && !isDriver(request.getTrip(), user)) {
            throw notFound();
        }
    }

    private static boolean isDriver(Trip trip, User user) {
        return trip.getDriver().getId().equals(user.getId());
    }

    private static void ensureOpen(Trip trip) {
        if (trip.getStatus() != TripStatus.PUBLISHED || !trip.getDepartureAt().isAfter(OffsetDateTime.now())) {
            throw conflict("publication_closed");
        }
    }

    private void ensureListed(Trip trip) {
        if (trip.getRemovedAt() != null || trip.getVehicle().isRestricted()
                || restrictionService.isRestricted(trip.getDriver().getId())) {
            throw conflict("publication_closed");
        }
    }

    private void ensureSeat(Trip trip) {
        if (passengerRequestRepository.countByTrip_IdAndStatus(trip.getId(), PassengerRequestStatus.CONFIRMED)
                >= trip.getOfferedSeats()) throw conflict("no_seats");
    }

    private void closeExpired() {
        passengerRequestRepository.closeExpired(OffsetDateTime.now(), PassengerRequestStatus.PENDING,
                PassengerRequestStatus.CLOSED);
    }

    private void expire(PassengerRequest request) {
        if (request.getStatus() == PassengerRequestStatus.PENDING
                && !request.getTrip().getDepartureAt().isAfter(OffsetDateTime.now())) {
            request.setStatus(PassengerRequestStatus.CLOSED);
            passengerRequestRepository.flush();
            if (eventNotifications != null) eventNotifications.send(request.getPassenger(), null,
                    NotificationType.REQUEST_CLOSED, "PASSENGER_REQUEST", request.getId(),
                    "/details.html?type=trip&id=" + request.getTrip().getId(), "expired");
        }
    }

    private PassengerRequestResponse save(PassengerRequest request) {
        return response(passengerRequestRepository.saveAndFlush(request));
    }

    private PageResponse<PassengerRequestResponse> responses(Page<PassengerRequest> page, User user) {
        var states = reviewService.passengerStates(page.getContent(), user);
        return toPage(page, request -> response(request, states.get(request.getId())));
    }

    private PassengerRequestResponse response(PassengerRequest request) {
        var state = reviewService.passengerStates(List.of(request), userService.getCurrentUser()).get(request.getId());
        return response(request, state);
    }

    private PassengerRequestResponse response(PassengerRequest request, ReviewStateResponse review) {
        return new PassengerRequestResponse(request.getId(), request.getPublicId(), request.getTrip().getId(), toSummary(request.getPassenger()),
                request.getStatus(), request.getAgreedPrice() == null ? null : request.getAgreedPrice().toPlainString(),
                toBishkek(request.getCreatedAt()), toBishkek(request.getUpdatedAt()), review.canReview(), review.myReview());
    }
}