package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AdminActionResponse;
import kg.attractor.sapargo.dto.AdminOrderResponse;
import kg.attractor.sapargo.dto.AdminOrderSummaryResponse;
import kg.attractor.sapargo.dto.AdminRestrictionResponse;
import kg.attractor.sapargo.dto.LocationResponse;
import kg.attractor.sapargo.dto.OrderConditionsResponse;
import kg.attractor.sapargo.dto.OrderHistoryResponse;
import kg.attractor.sapargo.dto.OrderParticipantResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.dto.StatusHistoryResponse;
import kg.attractor.sapargo.dto.UserSummaryResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.AdminAction;
import kg.attractor.sapargo.models.CargoOffer;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.FreeTransport;
import kg.attractor.sapargo.models.FreeTransportRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.ParcelOffer;
import kg.attractor.sapargo.models.ParcelOrder;
import kg.attractor.sapargo.models.ParcelRequest;
import kg.attractor.sapargo.models.PassengerRequest;
import kg.attractor.sapargo.models.RideOffer;
import kg.attractor.sapargo.models.RideRequest;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import kg.attractor.sapargo.models.enums.CargoOfferStatus;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.FreeTransportRequestStatus;
import kg.attractor.sapargo.models.enums.FreeTransportStatus;
import kg.attractor.sapargo.models.enums.ListingType;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.ParcelOfferStatus;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import kg.attractor.sapargo.models.enums.ParcelRequestStatus;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import kg.attractor.sapargo.models.enums.RideOfferStatus;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import kg.attractor.sapargo.repository.AdminActionRepository;
import kg.attractor.sapargo.repository.AdminOrderQueryRepository;
import kg.attractor.sapargo.repository.CargoOfferRepository;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.FreeTransportRepository;
import kg.attractor.sapargo.repository.FreeTransportRequestRepository;
import kg.attractor.sapargo.repository.ParcelOfferRepository;
import kg.attractor.sapargo.repository.ParcelOrderRepository;
import kg.attractor.sapargo.repository.ParcelRequestRepository;
import kg.attractor.sapargo.repository.PassengerRequestRepository;
import kg.attractor.sapargo.repository.RideOfferRepository;
import kg.attractor.sapargo.repository.RideRequestRepository;
import kg.attractor.sapargo.repository.StatusHistoryRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.AdminActionService;
import kg.attractor.sapargo.service.AdminOrderService;
import kg.attractor.sapargo.service.AdminRestrictionService;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.OrderHistoryService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.conflict;
import static kg.attractor.sapargo.service.impl.OfferMapper.money;
import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.toPublicVehicle;
import static kg.attractor.sapargo.service.impl.OfferMapper.trimToNull;

@Service
@Transactional(readOnly = true)
public class OrderModerationServiceImpl implements AdminOrderService, OrderHistoryService {
    private static final String CUSTOMER = "CUSTOMER";
    private static final String DRIVER = "DRIVER";

    private final AdminOrderQueryRepository orders;
    private final PassengerRequestRepository passengerRequests;
    private final ParcelRequestRepository parcelRequests;
    private final TripRepository trips;
    private final CargoRequestRepository cargoRequests;
    private final CargoOfferRepository cargoOffers;
    private final ParcelOrderRepository parcelOrders;
    private final ParcelOfferRepository parcelOffers;
    private final RideRequestRepository rideRequests;
    private final RideOfferRepository rideOffers;
    private final FreeTransportRequestRepository freeTransportRequests;
    private final FreeTransportRepository freeTransports;
    private final VehicleRepository vehicles;
    private final StatusHistoryRepository history;
    private final AdminActionRepository actionRepository;
    private final AdminActionService actions;
    private final RestrictionService restrictions;
    private final AdminRestrictionService adminRestrictions;
    private final NotificationService notifications;
    private final UserService users;

    public OrderModerationServiceImpl(AdminOrderQueryRepository orders, PassengerRequestRepository passengerRequests,
                                      ParcelRequestRepository parcelRequests, TripRepository trips,
                                      CargoRequestRepository cargoRequests, CargoOfferRepository cargoOffers,
                                      ParcelOrderRepository parcelOrders, ParcelOfferRepository parcelOffers,
                                      RideRequestRepository rideRequests, RideOfferRepository rideOffers,
                                      FreeTransportRequestRepository freeTransportRequests,
                                      FreeTransportRepository freeTransports, VehicleRepository vehicles,
                                      StatusHistoryRepository history, AdminActionRepository actionRepository,
                                      AdminActionService actions, RestrictionService restrictions,
                                      AdminRestrictionService adminRestrictions, NotificationService notifications,
                                      UserService users) {
        this.orders = orders;
        this.passengerRequests = passengerRequests;
        this.parcelRequests = parcelRequests;
        this.trips = trips;
        this.cargoRequests = cargoRequests;
        this.cargoOffers = cargoOffers;
        this.parcelOrders = parcelOrders;
        this.parcelOffers = parcelOffers;
        this.rideRequests = rideRequests;
        this.rideOffers = rideOffers;
        this.freeTransportRequests = freeTransportRequests;
        this.freeTransports = freeTransports;
        this.vehicles = vehicles;
        this.history = history;
        this.actionRepository = actionRepository;
        this.actions = actions;
        this.restrictions = restrictions;
        this.adminRestrictions = adminRestrictions;
        this.notifications = notifications;
        this.users = users;
    }

    @Override
    public PageResponse<AdminOrderSummaryResponse> search(OrderType type, String status, UUID participantId,
                                                          int page, int size) {
        pageRequest(page, size);
        String statusFilter = trimToNull(status);
        if (statusFilter != null && statusFilter.length() > 30) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        List<AdminOrderSummaryResponse> items = orders.find(type, statusFilter, participantId, size, (long) page * size)
                .stream().map(OrderModerationServiceImpl::summary).toList();
        return new PageResponse<>(items, page, size, orders.count(type, statusFilter, participantId));
    }

    @Override
    public AdminOrderResponse findById(OrderType type, UUID id) {
        return detail(load(type, id, false));
    }

    @Override
    @Transactional
    public AdminOrderResponse cancel(OrderType type, UUID id, ReasonRequest request) {
        User admin = users.getCurrentUser();
        OrderView order = load(type, id, true);
        if (adminCancellation(order).isPresent()) return detail(order);
        if (!order.agreed()) throw conflict("invalid_state");
        User blocked = blockedParticipant(order).orElseThrow(() -> conflict("participant_not_blocked"));

        String reason = request.reason().trim();
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", Map.of("from", order.status(), "to", "CANCELLED"));
        changes.put("blockedUserId", blocked.getId());
        AdminAction action = actions.record(admin, AdminActionType.ORDER_CANCELLED, AdminTargetType.ORDER,
                type.name(), id, blocked.getId(), reason, changes);
        history.attachAdminAction(action.getId());
        order.cancel().run();
        trips.flush();
        notifications.orderCancelledByAdmin(List.of(order.customer(), order.driver()), action, order.link());
        return detail(load(type, id, false));
    }

    @Override
    public OrderHistoryResponse history(OrderType type, UUID id) {
        User user = users.getCurrentUser();
        OrderView order = load(type, id, false);
        if (!order.customer().getId().equals(user.getId()) && !order.driver().getId().equals(user.getId())) {
            throw OfferMapper.notFound();
        }
        Optional<AdminAction> cancellation = adminCancellation(order);
        return new OrderHistoryResponse(type, id, order.status(), cancellation.isPresent(),
                cancellation.map(AdminAction::getReason).orElse(null), statusHistory(order));
    }

    private AdminOrderResponse detail(OrderView order) {
        OffsetDateTime now = OffsetDateTime.now();
        List<OrderParticipantResponse> participants = List.of(
                participant(CUSTOMER, order.customer(), now), participant(DRIVER, order.driver(), now));
        List<AdminActionResponse> adminActions = actions.forTarget(AdminTargetType.ORDER, order.type().name(), order.id());
        boolean cancellable = order.agreed() && adminCancellation(order).isEmpty() && blockedParticipant(order).isPresent();
        return new AdminOrderResponse(order.type(), order.id(), order.status(), toBishkek(order.createdAt()),
                toBishkek(order.updatedAt()), order.conditions(), participants, statusHistory(order), adminActions,
                cancellable, order.link());
    }

    private OrderParticipantResponse participant(String role, User user, OffsetDateTime now) {
        List<AdminRestrictionResponse> active = restrictions.active(user.getId()).stream()
                .map(restriction -> adminRestrictions.toResponse(restriction, now)).toList();
        return new OrderParticipantResponse(role, user.getId(), user.getName(), user.getEmail(), user.getPhone(), active);
    }

    private List<StatusHistoryResponse> statusHistory(OrderView order) {
        return history.find(order.entities()).stream()
                .map(entry -> new StatusHistoryResponse(entry.entityType(), entry.entityId(), entry.status(),
                        toBishkek(entry.changedAt()), entry.adminActionId() != null,
                        entry.adminActionId() == null ? null : entry.reason()))
                .toList();
    }

    private Optional<AdminAction> adminCancellation(OrderView order) {
        return actionRepository.findFirstByActionAndTargetTypeAndTargetKindAndTargetId(AdminActionType.ORDER_CANCELLED,
                AdminTargetType.ORDER, order.type().name(), order.id());
    }

    private Optional<User> blockedParticipant(OrderView order) {
        return List.of(order.customer(), order.driver()).stream()
                .filter(user -> restrictions.activeLogin(user.getId()).isPresent())
                .findFirst();
    }

    private OrderView load(OrderType type, UUID id, boolean lock) {
        return switch (type) {
            case PASSENGER -> passenger(id, lock);
            case PARCEL -> parcel(id, lock);
            case CARGO, ANIMALS -> cargo(type, id, lock);
            case PARCEL_ORDER -> parcelOrder(id, lock);
            case RIDE -> ride(id, lock);
            case FREE_TRANSPORT -> freeTransport(id, lock);
        };
    }

    private OrderView passenger(UUID id, boolean lock) {
        if (lock) {
            UUID tripId = passengerRequests.findTripIdById(id).orElseThrow(OfferMapper::notFound);
            trips.findByIdForUpdate(tripId).orElseThrow(OfferMapper::notFound);
        }
        PassengerRequest request = passengerRequests.findById(id).orElseThrow(OfferMapper::notFound);
        Trip trip = request.getTrip();
        BigDecimal price = request.getAgreedPrice() != null ? request.getAgreedPrice() : trip.getPricePerPassenger();
        OrderConditionsResponse conditions = new OrderConditionsResponse(location(trip.getFrom()), location(trip.getTo()),
                null, toBishkek(trip.getDepartureAt()), null, price(price), null, 1, null, trip.getComment(),
                toPublicVehicle(trip.getVehicle()));
        return new OrderView(OrderType.PASSENGER, id, request.getStatus().name(), request.getCreatedAt(),
                request.getUpdatedAt(), request.getPassenger(), trip.getDriver(), conditions,
                Map.of("PASSENGER_REQUEST", id), request.getStatus() == PassengerRequestStatus.CONFIRMED,
                AdminListingServiceImpl.link(ListingType.TRIP, trip.getId()),
                () -> request.setStatus(PassengerRequestStatus.CANCELLED));
    }

    private OrderView parcel(UUID id, boolean lock) {
        if (lock) {
            UUID tripId = parcelRequests.findTripIdById(id).orElseThrow(OfferMapper::notFound);
            trips.findByIdForUpdate(tripId).orElseThrow(OfferMapper::notFound);
        }
        ParcelRequest request = parcelRequests.findById(id).orElseThrow(OfferMapper::notFound);
        Trip trip = request.getTrip();
        OrderConditionsResponse conditions = new OrderConditionsResponse(location(trip.getFrom()), location(trip.getTo()),
                null, toBishkek(trip.getDepartureAt()), null, price(request.getPrice()), null, null,
                request.getDescription(), trip.getComment(), toPublicVehicle(trip.getVehicle()));
        return new OrderView(OrderType.PARCEL, id, request.getStatus().name(), request.getCreatedAt(),
                request.getUpdatedAt(), request.getSender(), trip.getDriver(), conditions,
                Map.of("PARCEL_REQUEST", id), request.getStatus() == ParcelRequestStatus.CONFIRMED,
                AdminListingServiceImpl.link(ListingType.TRIP, trip.getId()),
                () -> request.setStatus(ParcelRequestStatus.CANCELLED));
    }

    private OrderView cargo(OrderType type, UUID id, boolean lock) {
        CargoRequest request = (lock ? cargoRequests.findByIdForUpdate(id) : cargoRequests.findById(id))
                .orElseThrow(OfferMapper::notFound);
        CargoRequestKind kind = type == OrderType.ANIMALS ? CargoRequestKind.ANIMALS : CargoRequestKind.CARGO;
        if (request.getRequestType() != kind) throw OfferMapper.notFound();
        CargoOffer offer = cargoOffers.findByCargoRequest_IdAndStatus(id, CargoOfferStatus.ACCEPTED).stream()
                .findFirst().orElseThrow(OfferMapper::notFound);
        String description = kind == CargoRequestKind.ANIMALS
                ? request.getAnimalType() + ", " + request.getAnimalCount()
                : request.getCargoType();
        OrderConditionsResponse conditions = new OrderConditionsResponse(location(request.getFrom()),
                location(request.getTo()), null, toBishkek(request.getDepartureAt()), null, price(offer.getPrice()),
                null, null, description, request.getComment(), toPublicVehicle(offer.getVehicle()));
        Map<String, UUID> entities = new LinkedHashMap<>();
        entities.put("CARGO_REQUEST", id);
        entities.put("CARGO_OFFER", offer.getId());
        return new OrderView(type, id, request.getStatus().name(), request.getCreatedAt(), request.getUpdatedAt(),
                request.getClient(), offer.getVehicle().getOwner(), conditions, entities,
                request.getStatus() == CargoRequestStatus.DRIVER_SELECTED,
                AdminListingServiceImpl.link(type == OrderType.ANIMALS ? ListingType.ANIMALS : ListingType.CARGO, id),
                () -> request.setStatus(CargoRequestStatus.CANCELLED));
    }

    private OrderView parcelOrder(UUID id, boolean lock) {
        ParcelOrder order = (lock ? parcelOrders.findByIdForUpdate(id) : parcelOrders.findById(id))
                .orElseThrow(OfferMapper::notFound);
        ParcelOffer offer = parcelOffers.findByParcelOrder_IdAndStatus(id, ParcelOfferStatus.ACCEPTED).stream()
                .findFirst().orElseThrow(OfferMapper::notFound);
        OrderConditionsResponse conditions = new OrderConditionsResponse(location(order.getFrom()),
                location(order.getTo()), null, toBishkek(offer.getPickupAt()), order.getDeliveryDate(),
                price(offer.getPrice()), null, null, order.getDescription(), offer.getComment(),
                toPublicVehicle(offer.getVehicle()));
        Map<String, UUID> entities = new LinkedHashMap<>();
        entities.put("PARCEL_ORDER", id);
        entities.put("PARCEL_OFFER", offer.getId());
        return new OrderView(OrderType.PARCEL_ORDER, id, order.getStatus().name(), order.getCreatedAt(),
                order.getUpdatedAt(), order.getSender(), offer.getVehicle().getOwner(), conditions, entities,
                order.getStatus() == ParcelOrderStatus.DRIVER_SELECTED,
                AdminListingServiceImpl.link(ListingType.PARCEL_ORDER, id),
                () -> order.setStatus(ParcelOrderStatus.CANCELLED));
    }

    private OrderView ride(UUID id, boolean lock) {
        RideRequest ride = (lock ? rideRequests.findByIdForUpdate(id) : rideRequests.findById(id))
                .orElseThrow(OfferMapper::notFound);
        RideOffer offer = rideOffers.findByRideRequestIdAndStatus(id, RideOfferStatus.ACCEPTED).stream().findFirst()
                .or(() -> rideOffers.findByRideRequestIdAndStatus(id, RideOfferStatus.CANCELLED).stream().findFirst())
                .orElseThrow(OfferMapper::notFound);
        OrderConditionsResponse conditions = new OrderConditionsResponse(location(ride.getFrom()), location(ride.getTo()),
                null, toBishkek(ride.getDepartureAt()), null, price(offer.getPrice()), null, ride.getPassengers(),
                null, ride.getComment(), vehicles.findByOwner_Id(offer.getDriver().getId())
                .map(OfferMapper::toPublicVehicle).orElse(null));
        Map<String, UUID> entities = new LinkedHashMap<>();
        entities.put("RIDE_REQUEST", id);
        entities.put("RIDE_OFFER", offer.getId());
        return new OrderView(OrderType.RIDE, id, ride.getStatus().name(), ride.getCreatedAt(), ride.getUpdatedAt(),
                ride.getPassenger(), offer.getDriver(), conditions, entities,
                ride.getStatus() == RideRequestStatus.DRIVER_SELECTED,
                AdminListingServiceImpl.link(ListingType.RIDE_REQUEST, id),
                () -> {
                    offer.setStatus(RideOfferStatus.CANCELLED);
                    ride.setStatus(RideRequestStatus.CANCELLED);
                });
    }

    private OrderView freeTransport(UUID id, boolean lock) {
        if (lock) {
            UUID transportId = freeTransportRequests.findFreeTransportIdById(id).orElseThrow(OfferMapper::notFound);
            freeTransports.findByIdForUpdate(transportId).orElseThrow(OfferMapper::notFound);
        }
        FreeTransportRequest request = freeTransportRequests.findById(id).orElseThrow(OfferMapper::notFound);
        FreeTransport transport = request.getFreeTransport();
        OrderConditionsResponse conditions = new OrderConditionsResponse(location(transport.getFrom()),
                location(transport.getTo()), location(transport.getArea()), null, request.getDate(),
                price(transport.getPrice()), transport.getPriceUnit().name(), null, request.getDescription(),
                request.getComment(), toPublicVehicle(transport.getVehicle()));
        return new OrderView(OrderType.FREE_TRANSPORT, id, request.getStatus().name(), request.getCreatedAt(),
                request.getUpdatedAt(), request.getClient(), transport.getDriver(), conditions,
                Map.of("FREE_TRANSPORT_REQUEST", id), request.getStatus() == FreeTransportRequestStatus.ACCEPTED,
                AdminListingServiceImpl.link(ListingType.FREE_TRANSPORT, transport.getId()),
                () -> {
                    request.setStatus(FreeTransportRequestStatus.CANCELLED);
                    transport.setStatus(FreeTransportStatus.WITHDRAWN);
                });
    }

    private static AdminOrderSummaryResponse summary(AdminOrderQueryRepository.Row row) {
        return new AdminOrderSummaryResponse(row.type(), row.id(), row.status(),
                new UserSummaryResponse(row.customerId(), row.customerName()),
                new UserSummaryResponse(row.driverId(), row.driverName()), row.from(), row.to(),
                toBishkek(row.departureAt()), row.date(), price(row.price()), toBishkek(row.createdAt()),
                toBishkek(row.updatedAt()));
    }

    private static BigDecimal price(BigDecimal value) {
        return value == null ? null : money(value);
    }

    private static LocationResponse location(Location value) {
        return value == null ? null : new LocationResponse(value.getLabel(), value.getLatitude(), value.getLongitude(),
                value.getLocalityKey(), value.getLocalityName());
    }

    private record OrderView(OrderType type, UUID id, String status, OffsetDateTime createdAt,
                             OffsetDateTime updatedAt, User customer, User driver, OrderConditionsResponse conditions,
                             Map<String, UUID> entities, boolean agreed, String link, Runnable cancel) {
    }
}
