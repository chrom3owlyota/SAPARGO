package kg.attractor.sapargo.service.impl;

import org.jspecify.annotations.Nullable;
import kg.attractor.sapargo.service.DriverBalanceService;
import kg.attractor.sapargo.models.enums.OrderType;

import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.models.enums.NotificationType;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static kg.attractor.sapargo.service.impl.OfferMapper.*;

@Service
@Transactional(readOnly = true)
public class PublicationService {
    private final NotificationService eventNotifications;
    private final CancellationService cancellations;

    private final TripRepository trips;
    private final CargoRequestRepository cargo;
    private final PassengerRequestRepository passengers;
    private final ParcelRequestRepository parcels;
    private final CargoOfferRepository offers;
    private final TripService tripCreation;
    private final CargoRequestService cargoCreation;
    private final UserService users;
    private final DriverBalanceService balances;
    private final CatalogService catalog;

    public PublicationService(TripRepository trips, CargoRequestRepository cargo,
                              PassengerRequestRepository passengers, ParcelRequestRepository parcels,
                              CargoOfferRepository offers, TripService tripCreation,
                              CargoRequestService cargoCreation, UserService users, DriverBalanceService balances,
                              CatalogService catalog,
                              @Nullable NotificationService eventNotifications,
                              @Nullable CancellationService cancellations) {
        this.eventNotifications = eventNotifications;
        this.cancellations = cancellations;
        this.trips = trips; this.cargo = cargo; this.passengers = passengers; this.parcels = parcels;
        this.offers = offers; this.tripCreation = tripCreation; this.cargoCreation = cargoCreation; this.users = users; this.balances = balances;
        this.catalog = catalog;
    }

    @Transactional
    public TripResponse createTrip(TripCreateRequest request) {
        Trip trip = tripCreation.create(request);
        trips.flush();
        return tripResponse(trip);
    }

    @Transactional
    public CargoRequestResponse createCargo(CargoRequestCreateRequest request) {
        CargoRequest requestEntity = cargoCreation.create(request);
        cargo.flush();
        return cargoResponse(requestEntity);
    }

    @Transactional
    public CargoRequestResponse createAnimalRequest(AnimalRequestCreateRequest request) {
        CargoRequest requestEntity = cargoCreation.createAnimals(request);
        cargo.flush();
        return cargoResponse(requestEntity);
    }

    @Transactional
    public TripResponse updateTrip(UUID id, TripCreateRequest request) {
        Trip trip = lockOwnTrip(id);
        if (trip.getStatus() != TripStatus.PUBLISHED || !trip.getDepartureAt().isAfter(OffsetDateTime.now())
                || trip.getRemovedAt() != null) throw conflict("publication_closed");
        if (passengers.countByTrip_IdAndStatus(id, PassengerRequestStatus.CONFIRMED) > 0
                || !parcels.findByTrip_IdAndStatusIn(id, List.of(ParcelRequestStatus.CONFIRMED)).isEmpty())
            throw conflict("publication_locked");
        if (request.vehicleId() != null && !request.vehicleId().equals(trip.getVehicle().getId())) throw forbidden();
        return tripResponse(tripCreation.update(trip, request));
    }

    @Transactional
    public CargoRequestResponse updateCargo(UUID id, CargoRequestCreateRequest request) {
        CargoRequest entity = lockOwnCargo(id, CargoRequestKind.CARGO);
        return cargoResponse(cargoCreation.update(entity, request));
    }

    @Transactional
    public CargoRequestResponse updateAnimalRequest(UUID id, AnimalRequestCreateRequest request) {
        CargoRequest entity = lockOwnCargo(id, CargoRequestKind.ANIMALS);
        return cargoResponse(cargoCreation.updateAnimals(entity, request));
    }

    private CargoRequest lockOwnCargo(UUID id, CargoRequestKind kind) {
        UUID userId = users.getCurrentUser().getId();
        CargoRequest request = cargo.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (request.getRequestType() != kind) throw notFound();
        if (!request.getClient().getId().equals(userId)) throw forbidden();
        if (request.getStatus() == CargoRequestStatus.DRIVER_SELECTED) throw conflict("publication_locked");
        if (request.getStatus() != CargoRequestStatus.OPEN || !request.getDepartureAt().isAfter(OffsetDateTime.now())
                || request.getRemovedAt() != null) throw conflict("publication_closed");
        return request;
    }

    public PageResponse<TripResponse> searchTrips(String from, String to, LocalDate date,
                                                  String mode, int page, int size) {
        return searchTrips(from, to, date, mode, null, null, null, page, size);
    }

    public PageResponse<TripResponse> searchTrips(String from, String to, LocalDate date,
                                                  String mode, Integer minSeats, BigDecimal maxPrice,
                                                  String vehicleType, int page, int size) {
        return searchTrips(from, to, date, mode, minSeats, maxPrice, vehicleType, null, page, size);
    }

    public PageResponse<TripResponse> searchTrips(String from, String to, LocalDate date,
                                                  String mode, Integer minSeats, BigDecimal maxPrice,
                                                  String vehicleType, Boolean allowsAnimals, int page, int size) {
        if (!"passenger".equals(mode) && !"parcel".equals(mode)) throw invalid("mode");
        DateLimit.check("date", date);
        if ("parcel".equals(mode) && (minSeats != null || allowsAnimals != null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        Pageable pageable = searchPage(page, size);
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime dateFrom = date == null ? now : start(date);
        OffsetDateTime dateTo = dateFrom.plusDays(1);
        return tripPage(trips.search(TripStatus.PUBLISHED, now, trimToNull(from), trimToNull(to),
                date != null, dateFrom, dateTo, "parcel".equals(mode), PassengerRequestStatus.CONFIRMED,
                minSeats, maxPrice, vehicleType, "passenger".equals(mode) ? allowsAnimals : null, pageable));
    }

    public PageResponse<CargoRequestResponse> searchCargo(String from, String to, LocalDate date,
                                                          String type, int page, int size) {
        return searchCargo(from, to, date, type, null, page, size);
    }

    public PageResponse<CargoRequestResponse> searchCargo(String from, String to, LocalDate date,
                                                          String type, CargoSort sort, int page, int size) {
        return searchCargo(from, to, date, type, sort, null, page, size);
    }

    public PageResponse<CargoRequestResponse> searchCargo(String from, String to, LocalDate date,
                                                          String type, CargoSort sort, BigDecimal maxPrice, int page, int size) {
        return searchCargo(from, to, date, type, sort, maxPrice, null, page, size);
    }

    public PageResponse<CargoRequestResponse> searchCargo(String from, String to, LocalDate date, String type,
                                                          CargoSort sort, BigDecimal maxPrice, String serviceCategory, int page, int size) {
        DateLimit.check("date", date);
        Pageable pageable = cargoPage(page, size, sort);
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime dateFrom = date == null ? now : start(date);
        OffsetDateTime dateTo = dateFrom.plusDays(1);
        return toPage(cargo.search(CargoRequestStatus.OPEN, now, trimToNull(from), trimToNull(to),
                date != null, dateFrom, dateTo, type, CargoRequestKind.CARGO, maxPrice,
                trimToNull(serviceCategory), pageable), this::cargoResponse);
    }

    public PageResponse<CargoRequestResponse> searchAnimals(String from, String to, LocalDate date,
                                                            String type, int page, int size) {
        return searchAnimals(from, to, date, type, null, page, size);
    }

    public PageResponse<CargoRequestResponse> searchAnimals(String from, String to, LocalDate date,
                                                            String type, CargoSort sort, int page, int size) {
        return searchAnimals(from, to, date, type, sort, null, page, size);
    }

    public PageResponse<CargoRequestResponse> searchAnimals(String from, String to, LocalDate date,
                                                            String type, CargoSort sort, BigDecimal maxPrice, int page, int size) {
        return searchAnimals(from, to, date, type, sort, maxPrice, null, page, size);
    }

    public PageResponse<CargoRequestResponse> searchAnimals(String from, String to, LocalDate date, String type,
                                                            CargoSort sort, BigDecimal maxPrice, String serviceCategory, int page, int size) {
        DateLimit.check("date", date);
        Pageable pageable = cargoPage(page, size, sort);
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime dateFrom = date == null ? now : start(date);
        OffsetDateTime dateTo = dateFrom.plusDays(1);
        return toPage(cargo.search(CargoRequestStatus.OPEN, now, trimToNull(from), trimToNull(to),
                date != null, dateFrom, dateTo, type, CargoRequestKind.ANIMALS, maxPrice,
                trimToNull(serviceCategory), pageable), this::cargoResponse);
    }

    public PageResponse<CargoRequestResponse> myAnimals(int page, int size) {
        UUID clientId = users.getCurrentUser().getId();
        return toPage(cargo.findByClientAndRequestType(clientId, CargoRequestKind.ANIMALS, pageRequest(page, size)), this::cargoResponse);
    }

    public TripResponse getTrip(UUID id) { return tripResponse(trips.findById(id).orElseThrow(OfferMapper::notFound)); }
    public CargoRequestResponse getCargo(UUID id) { return cargoResponse(cargo.findById(id).orElseThrow(OfferMapper::notFound)); }
    public CargoRequestResponse getAnimalRequest(UUID id) {
        CargoRequest request = cargo.findById(id).orElseThrow(OfferMapper::notFound);
        if (request.getRequestType() != CargoRequestKind.ANIMALS) throw OfferMapper.notFound();
        return cargoResponse(request);
    }
    public PageResponse<TripResponse> myTrips(MyScope scope, int page, int size) {
        UUID driverId = users.getCurrentUser().getId();
        Pageable pageable = pageRequest(page, size);
        if (scope == null) return tripPage(trips.findByDriver_Id(driverId, pageable));
        OffsetDateTime now = OffsetDateTime.now();
        return tripPage(scope == MyScope.ACTIVE
                ? trips.findActiveByDriver(driverId, now, TripStatus.PUBLISHED, PassengerRequestStatus.CONFIRMED,
                ParcelRequestStatus.CONFIRMED, pageable)
                : trips.findHistoryByDriver(driverId, now, TripStatus.PUBLISHED, PassengerRequestStatus.CONFIRMED,
                ParcelRequestStatus.CONFIRMED, pageable));
    }
    public PageResponse<CargoRequestResponse> myCargo(MyScope scope, int page, int size) {
        UUID clientId = users.getCurrentUser().getId();
        Pageable pageable = pageRequest(page, size);
        OffsetDateTime now = OffsetDateTime.now();
        Page<CargoRequest> result;
        if (scope == null) result = cargo.findByClient_Id(clientId, pageable);
        else if (scope == MyScope.ACTIVE) result = cargo.findActiveByClient(clientId, CargoRequestStatus.OPEN,
                CargoRequestStatus.DRIVER_SELECTED, now, pageable);
        else result = cargo.findHistoryByClient(clientId, CargoRequestStatus.OPEN,
                    CargoRequestStatus.DRIVER_SELECTED, now, pageable);
        return toPage(result, this::cargoResponse);
    }

    @Transactional
    public TripResponse changeSeats(UUID id, int seats) {
        Trip trip = lockOwnTrip(id);
        if (trip.getStatus() != TripStatus.PUBLISHED || !trip.getDepartureAt().isAfter(OffsetDateTime.now())
                || trip.getRemovedAt() != null)
            throw conflict("publication_closed");
        VehicleSnapshot snapshot = trip.getVehicleSnapshot();
        VehicleSnapshot vehicle = snapshot == null ? VehicleSnapshot.from(trip.getVehicle()) : snapshot;
        TripSeats.validate(vehicle, catalog.cargoVehicle(vehicle.getType()), seats, trip.isAllowsParcels());
        if (seats < passengers.countByTrip_IdAndStatus(id, PassengerRequestStatus.CONFIRMED))
            throw conflict("seats_below_confirmed");
        trip.setOfferedSeats(seats);
        trips.flush();
        return tripResponse(trip);
    }

    @Transactional
    public TripResponse finishTrip(UUID id, boolean complete) {
        Trip trip = lockOwnTrip(id);
        TripStatus target = complete ? TripStatus.COMPLETED : TripStatus.CANCELLED;
        if (trip.getStatus() == target) return tripResponse(trip);
        if (trip.getStatus() != TripStatus.PUBLISHED) throw conflict("invalid_state");
        if (complete) requireDeparted(trip.getDepartureAt(), OffsetDateTime.now());
        for (PassengerRequest request : passengers.findByTrip_IdAndStatusIn(id,
                List.of(PassengerRequestStatus.PENDING, PassengerRequestStatus.CONFIRMED))) {
            boolean accepted = request.getStatus() == PassengerRequestStatus.CONFIRMED;
            if (complete && accepted) balances.charge(trip.getDriver(), OrderType.PASSENGER, request.getId(),
                    balances.vehicleType(trip.getVehicleSnapshot(), trip.getVehicle()),
                    request.getAgreedPrice() == null ? trip.getPricePerPassenger() : request.getAgreedPrice(),
                    "/details.html?type=trip&id=" + id);
            request.setStatus(complete
                    ? (accepted ? PassengerRequestStatus.COMPLETED : PassengerRequestStatus.CLOSED)
                    : PassengerRequestStatus.CANCELLED);
            if (!complete && accepted && cancellations != null) cancellations.recordUser(OrderType.PASSENGER,
                    request.getId(), trip.getDriver(), RoleName.DRIVER, CancellationService.PUBLICATION_CANCELLED);
            if (eventNotifications != null) eventNotifications.send(request.getPassenger(), trip.getDriver(),
                    accepted ? (complete ? NotificationType.ORDER_COMPLETED : NotificationType.ORDER_CANCELLED)
                            : NotificationType.REQUEST_CLOSED, "PASSENGER_REQUEST", request.getId(),
                    "/details.html?type=trip&id=" + id, accepted ? null : "listing_withdrawn");
        }
        for (ParcelRequest request : parcels.findByTrip_IdAndStatusIn(id,
                List.of(ParcelRequestStatus.WAITING_PRICE, ParcelRequestStatus.PRICE_OFFERED, ParcelRequestStatus.CONFIRMED))) {
            boolean accepted = request.getStatus() == ParcelRequestStatus.CONFIRMED;
            if (complete && accepted) balances.charge(trip.getDriver(), OrderType.PARCEL, request.getId(),
                    balances.vehicleType(trip.getVehicleSnapshot(), trip.getVehicle()), request.getPrice(),
                    "/details.html?type=trip&id=" + id);
            request.setStatus(complete
                    ? (accepted ? ParcelRequestStatus.COMPLETED : ParcelRequestStatus.CLOSED)
                    : ParcelRequestStatus.CANCELLED);
            if (!complete && accepted && cancellations != null) cancellations.recordUser(OrderType.PARCEL,
                    request.getId(), trip.getDriver(), RoleName.DRIVER, CancellationService.PUBLICATION_CANCELLED);
            if (eventNotifications != null) eventNotifications.send(request.getSender(), trip.getDriver(),
                    accepted ? (complete ? NotificationType.ORDER_COMPLETED : NotificationType.ORDER_CANCELLED)
                            : NotificationType.REQUEST_CLOSED, "PARCEL_REQUEST", request.getId(),
                    "/details.html?type=trip&id=" + id, accepted ? null : "listing_withdrawn");
        }
        trip.setStatus(target);
        trips.flush();
        return tripResponse(trip);
    }

    @Transactional
    public CargoRequestResponse finishCargo(UUID id, boolean complete) {
        UUID userId = users.getCurrentUser().getId();
        CargoRequest request = cargo.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        boolean selectedDriver = offers.findByCargoRequest_IdAndStatus(id, CargoOfferStatus.ACCEPTED).stream()
                .anyMatch(offer -> offer.getVehicle().getOwner().getId().equals(userId));
        boolean author = request.getClient().getId().equals(userId);
        if (complete ? !selectedDriver : !author && !selectedDriver) throw forbidden();
        CargoRequestStatus target = complete ? CargoRequestStatus.COMPLETED : CargoRequestStatus.CANCELLED;
        if (request.getStatus() == target) return cargoResponse(request);
        if (request.getStatus() != CargoRequestStatus.OPEN && request.getStatus() != CargoRequestStatus.DRIVER_SELECTED)
            throw conflict("invalid_state");
        if (complete && request.getStatus() != CargoRequestStatus.DRIVER_SELECTED) throw conflict("invalid_state");
        if (complete) requireDeparted(request.getDepartureAt(), OffsetDateTime.now());
        if (!complete && request.getStatus() == CargoRequestStatus.DRIVER_SELECTED && cancellations != null)
            cancellations.recordUser(request.getRequestType() == CargoRequestKind.ANIMALS ? OrderType.ANIMALS : OrderType.CARGO,
                    request.getId(), users.getCurrentUser(), author ? RoleName.CLIENT : RoleName.DRIVER,
                    CancellationService.PARTICIPANT_CANCELLED);
        for (CargoOffer pending : offers.findByCargoRequest_IdAndStatus(id, CargoOfferStatus.PENDING)) {
            pending.setStatus(CargoOfferStatus.NOT_SELECTED);
            if (eventNotifications != null) eventNotifications.send(pending.getVehicle().getOwner(),
                    users.getCurrentUser(), NotificationType.OFFER_NOT_SELECTED, "CARGO_OFFER", pending.getId(),
                    "/details.html?type=cargo&id=" + id, "listing_withdrawn");
        }
        if (request.getStatus() == CargoRequestStatus.DRIVER_SELECTED && eventNotifications != null) {
            for (CargoOffer selected : offers.findByCargoRequest_IdAndStatus(id, CargoOfferStatus.ACCEPTED)) {
                User recipient = request.getClient().getId().equals(userId)
                        ? selected.getVehicle().getOwner() : request.getClient();
                eventNotifications.send(recipient, users.getCurrentUser(),
                        complete ? NotificationType.ORDER_COMPLETED : NotificationType.ORDER_CANCELLED,
                        "CARGO_REQUEST", request.getId(), "/details.html?type=cargo&id=" + id, null);
            }
        }
        if (complete) {
            CargoOffer selected = offers.findByCargoRequest_IdAndStatus(id, CargoOfferStatus.ACCEPTED)
                    .stream().findFirst().orElseThrow(OfferMapper::notFound);
            balances.charge(selected.getVehicle().getOwner(),
                    request.getRequestType() == CargoRequestKind.ANIMALS ? OrderType.ANIMALS : OrderType.CARGO,
                    id, balances.vehicleType(selected.getVehicleSnapshot(), selected.getVehicle()),
                    request.getServiceCategory(), selected.getPrice(),
                    "/details.html?type=" + (request.getRequestType() == CargoRequestKind.ANIMALS ? "animals" : "cargo") + "&id=" + id);
        }
        request.setStatus(target);
        cargo.flush();
        return cargoResponse(request);
    }

    private Trip lockOwnTrip(UUID id) {
        UUID userId = users.getCurrentUser().getId();
        Trip trip = trips.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (!trip.getDriver().getId().equals(userId)) throw forbidden();
        return trip;
    }

    private PageResponse<TripResponse> tripPage(Page<Trip> page) {
        Map<UUID, Long> reserved = new HashMap<>();
        if (page.hasContent()) {
            List<UUID> ids = page.getContent().stream().map(Trip::getId).toList();
            for (TripSeatCount count : passengers.countSeatsByTripIds(ids,
                    List.of(PassengerRequestStatus.CONFIRMED, PassengerRequestStatus.COMPLETED))) {
                reserved.put(count.tripId(), count.seats());
            }
        }
        return toPage(page, trip -> tripResponse(trip, reserved.getOrDefault(trip.getId(), 0L)));
    }

    private TripResponse tripResponse(Trip trip) {
        long reserved = passengers.countByTrip_IdAndStatusIn(trip.getId(),
                List.of(PassengerRequestStatus.CONFIRMED, PassengerRequestStatus.COMPLETED));
        return tripResponse(trip, reserved);
    }

    private TripResponse tripResponse(Trip trip, long reserved) {
        return new TripResponse(trip.getId(), trip.getPublicId(), toSummary(trip.getDriver()), toPublicVehicle(trip.getVehicle(), trip.getVehicleSnapshot()),
                location(trip.getFrom()), location(trip.getTo()), toBishkek(trip.getDepartureAt()),
                trip.getOfferedSeats(), Math.max(0, trip.getOfferedSeats() - (int) reserved),
                trip.getPricePerPassenger() == null ? null : money(trip.getPricePerPassenger()),
                trip.isAllowsParcels(), trip.isAllowsBaggage(),
                trip.isAllowsPickupAtAddress(), trip.getPickupArea(), trip.isAllowsSmallCargo(),
                trip.isAllowsAnimals(), trip.getComment(), trip.getStatus(),
                trip.getStatus() == TripStatus.PUBLISHED && trip.getDepartureAt().isAfter(OffsetDateTime.now())
                        && trip.getRemovedAt() == null && !trip.getVehicle().isRestricted(),
                toBishkek(trip.getCreatedAt()), toBishkek(trip.getUpdatedAt()), trip.getContactMethod(), trip.getParcelPrice());
    }
    private CargoRequestResponse cargoResponse(CargoRequest request) {
        return new CargoRequestResponse(request.getId(), request.getPublicId(), toSummary(request.getClient()),
                location(request.getFrom()), location(request.getTo()), toBishkek(request.getDepartureAt()),
                request.getVehicleType(), request.getCargoType(),
                request.getWeightKg() == null ? null : request.getWeightKg().setScale(3),
                request.getDimensions(), optionalMoney(request.getBudget()), request.getComment(), request.getLoaders(),
                request.getStatus(),
                request.getStatus() == CargoRequestStatus.OPEN && request.getDepartureAt().isAfter(OffsetDateTime.now())
                        && request.getRemovedAt() == null,
                toBishkek(request.getCreatedAt()), toBishkek(request.getUpdatedAt()),
                request.getRequestType(), request.getAnimalType(), request.getAnimalCount(), request.getContactMethod(),
                request.getLengthM(), request.getWidthM(), request.getHeightM(), request.getServiceCategory());
    }
    private static LocationResponse location(Location value) {
        return new LocationResponse(value.getLabel(), value.getLatitude(), value.getLongitude(), value.getLocalityKey(), value.getLocalityName());
    }
    private static Pageable searchPage(int page, int size) {
        pageRequest(page, size);
        return PageRequest.of(page, size, Sort.by(Sort.Order.desc("boosted"), Sort.Order.asc("departureAt"), Sort.Order.asc("id")));
    }
    static Pageable cargoPage(int page, int size, CargoSort sort) {
        pageRequest(page, size);
        Sort order = switch (sort == null ? CargoSort.DEPARTURE : sort) {
            case DEPARTURE -> Sort.by(Sort.Order.desc("boosted"), Sort.Order.asc("departureAt"), Sort.Order.asc("id"));
            case PUBLISHED -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"));
            case PRICE_ASC -> Sort.by(Sort.Order.asc("budget"), Sort.Order.asc("departureAt"), Sort.Order.asc("id"));
            case PRICE_DESC -> Sort.by(Sort.Order.desc("budget"), Sort.Order.asc("departureAt"), Sort.Order.asc("id"));
        };
        return PageRequest.of(page, size, order);
    }
    private static OffsetDateTime start(LocalDate date) { return date.atStartOfDay(BISHKEK).toOffsetDateTime(); }
    static void validateDeparture(OffsetDateTime value) {
        if (value == null || !value.isAfter(OffsetDateTime.now()) || !value.getOffset().equals(ZoneOffset.ofHours(6)))
            throw invalid("departureAt");
        DateLimit.check("departureAt", value);
    }
    private static ApiException invalid(String field) {
        return new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of(field, "invalid"));
    }
}