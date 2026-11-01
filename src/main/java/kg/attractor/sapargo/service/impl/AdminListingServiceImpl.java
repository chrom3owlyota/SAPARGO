package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AdminListingResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.dto.UserSummaryResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.AdminAction;
import kg.attractor.sapargo.models.CargoOffer;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.FreeTransport;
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
import kg.attractor.sapargo.models.enums.FreeTransportRequestStatus;
import kg.attractor.sapargo.models.enums.ListingType;
import kg.attractor.sapargo.models.enums.ParcelOfferStatus;
import kg.attractor.sapargo.models.enums.ParcelRequestStatus;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import kg.attractor.sapargo.models.enums.RideOfferStatus;
import kg.attractor.sapargo.repository.AdminListingQueryRepository;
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
import kg.attractor.sapargo.service.AdminActionService;
import kg.attractor.sapargo.service.AdminListingService;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.BISHKEK;
import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.trimToNull;

@Service
@Transactional(readOnly = true)
public class AdminListingServiceImpl implements AdminListingService {
    private final AdminListingQueryRepository listings;
    private final TripRepository trips;
    private final CargoRequestRepository cargo;
    private final ParcelOrderRepository parcelOrders;
    private final RideRequestRepository rideRequests;
    private final FreeTransportRepository freeTransports;
    private final PassengerRequestRepository passengerRequests;
    private final ParcelRequestRepository parcelRequests;
    private final CargoOfferRepository cargoOffers;
    private final ParcelOfferRepository parcelOffers;
    private final RideOfferRepository rideOffers;
    private final FreeTransportRequestRepository freeTransportRequests;
    private final StatusHistoryRepository history;
    private final RestrictionService restrictions;
    private final AdminActionService actions;
    private final NotificationService notifications;
    private final UserService users;

    public AdminListingServiceImpl(AdminListingQueryRepository listings, TripRepository trips,
                                   CargoRequestRepository cargo, ParcelOrderRepository parcelOrders,
                                   RideRequestRepository rideRequests, FreeTransportRepository freeTransports,
                                   PassengerRequestRepository passengerRequests, ParcelRequestRepository parcelRequests,
                                   CargoOfferRepository cargoOffers, ParcelOfferRepository parcelOffers,
                                   RideOfferRepository rideOffers, FreeTransportRequestRepository freeTransportRequests,
                                   StatusHistoryRepository history, RestrictionService restrictions,
                                   AdminActionService actions, NotificationService notifications, UserService users) {
        this.listings = listings;
        this.trips = trips;
        this.cargo = cargo;
        this.parcelOrders = parcelOrders;
        this.rideRequests = rideRequests;
        this.freeTransports = freeTransports;
        this.passengerRequests = passengerRequests;
        this.parcelRequests = parcelRequests;
        this.cargoOffers = cargoOffers;
        this.parcelOffers = parcelOffers;
        this.rideOffers = rideOffers;
        this.freeTransportRequests = freeTransportRequests;
        this.history = history;
        this.restrictions = restrictions;
        this.actions = actions;
        this.notifications = notifications;
        this.users = users;
    }

    @Override
    public PageResponse<AdminListingResponse> search(ListingType type, UUID authorId, String status, Boolean removed,
                                                     String query, int page, int size) {
        pageRequest(page, size);
        String text = trimToNull(query);
        String statusFilter = trimToNull(status);
        if (text != null && text.length() > AdminUserServiceImpl.MAX_QUERY_LENGTH
                || statusFilter != null && statusFilter.length() > 30) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        var filter = new AdminListingQueryRepository.Filter(type, null, authorId, statusFilter, removed,
                text == null ? null : "%" + escape(text.toLowerCase(Locale.ROOT)) + "%");
        OffsetDateTime now = OffsetDateTime.now();
        LocalDate today = LocalDate.now(BISHKEK);
        List<AdminListingQueryRepository.Row> rows = listings.find(filter, now, today, size, (long) page * size);
        return new PageResponse<>(responses(rows), page, size, listings.count(filter, now, today));
    }

    @Override
    @Transactional
    public AdminListingResponse remove(ListingType type, UUID id, ReasonRequest request) {
        User admin = users.getCurrentUser();
        String reason = request.reason().trim();
        OffsetDateTime now = OffsetDateTime.now();
        Removal removal = switch (type) {
            case TRIP -> removeTrip(id, reason, now);
            case CARGO, ANIMALS -> removeCargo(type, id, reason, now);
            case PARCEL_ORDER -> removeParcelOrder(id, reason, now);
            case RIDE_REQUEST -> removeRideRequest(id, reason, now);
            case FREE_TRANSPORT -> removeFreeTransport(id, reason, now);
        };
        if (removal.changed()) {
            Map<String, Object> changes = new LinkedHashMap<>();
            changes.put("removed", Map.of("from", false, "to", true));
            changes.put("status", removal.status());
            changes.put("closedPending", removal.closePending().size());
            AdminAction action = actions.record(admin, AdminActionType.LISTING_REMOVED, AdminTargetType.LISTING,
                    type.name(), id, removal.author().getId(), reason, changes);
            history.attachAdminAction(action.getId());
            removal.closePending().forEach(Runnable::run);
            trips.flush();
            notifications.listingRemoved(removal.author(), action, link(type, id));
        }
        return single(type, id);
    }

    static String link(ListingType type, UUID id) {
        String page = switch (type) {
            case TRIP -> "trip";
            case CARGO, ANIMALS -> "cargo";
            case PARCEL_ORDER -> "parcel";
            case RIDE_REQUEST -> "ride";
            case FREE_TRANSPORT -> "free-transport";
        };
        return "/details.html?type=" + page + "&id=" + id;
    }

    private Removal removeTrip(UUID id, String reason, OffsetDateTime now) {
        Trip trip = trips.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (trip.getRemovedAt() != null) return Removal.unchanged(trip.getDriver());
        trip.setRemovedAt(now);
        trip.setRemovalReason(reason);
        List<Runnable> close = new ArrayList<>();
        for (PassengerRequest pending : passengerRequests.findByTrip_IdAndStatusIn(id,
                List.of(PassengerRequestStatus.PENDING))) {
            close.add(() -> pending.setStatus(PassengerRequestStatus.CLOSED));
        }
        for (ParcelRequest pending : parcelRequests.findByTrip_IdAndStatusIn(id,
                List.of(ParcelRequestStatus.WAITING_PRICE, ParcelRequestStatus.PRICE_OFFERED))) {
            close.add(() -> pending.setStatus(ParcelRequestStatus.CLOSED));
        }
        return new Removal(true, trip.getDriver(), trip.getStatus().name(), close);
    }

    private Removal removeCargo(ListingType type, UUID id, String reason, OffsetDateTime now) {
        CargoRequest request = cargo.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        CargoRequestKind kind = type == ListingType.ANIMALS ? CargoRequestKind.ANIMALS : CargoRequestKind.CARGO;
        if (request.getRequestType() != kind) throw OfferMapper.notFound();
        if (request.getRemovedAt() != null) return Removal.unchanged(request.getClient());
        request.setRemovedAt(now);
        request.setRemovalReason(reason);
        List<Runnable> close = new ArrayList<>();
        for (CargoOffer pending : cargoOffers.findByCargoRequest_IdAndStatus(id, CargoOfferStatus.PENDING)) {
            close.add(() -> pending.setStatus(CargoOfferStatus.NOT_SELECTED));
        }
        return new Removal(true, request.getClient(), request.getStatus().name(), close);
    }

    private Removal removeParcelOrder(UUID id, String reason, OffsetDateTime now) {
        ParcelOrder order = parcelOrders.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (order.getRemovedAt() != null) return Removal.unchanged(order.getSender());
        order.setRemovedAt(now);
        order.setRemovalReason(reason);
        List<Runnable> close = new ArrayList<>();
        for (ParcelOffer pending : parcelOffers.findByParcelOrder_IdAndStatus(id, ParcelOfferStatus.PENDING)) {
            close.add(() -> pending.setStatus(ParcelOfferStatus.NOT_SELECTED));
        }
        return new Removal(true, order.getSender(), order.getStatus().name(), close);
    }

    private Removal removeRideRequest(UUID id, String reason, OffsetDateTime now) {
        RideRequest ride = rideRequests.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (ride.getRemovedAt() != null) return Removal.unchanged(ride.getPassenger());
        ride.setRemovedAt(now);
        ride.setRemovalReason(reason);
        List<Runnable> close = new ArrayList<>();
        for (RideOffer pending : rideOffers.findByRideRequestIdAndStatus(id, RideOfferStatus.PENDING)) {
            close.add(() -> pending.setStatus(RideOfferStatus.NOT_SELECTED));
        }
        return new Removal(true, ride.getPassenger(), ride.getStatus().name(), close);
    }

    private Removal removeFreeTransport(UUID id, String reason, OffsetDateTime now) {
        FreeTransport transport = freeTransports.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (transport.getRemovedAt() != null) return Removal.unchanged(transport.getDriver());
        transport.setRemovedAt(now);
        transport.setRemovalReason(reason);
        List<Runnable> close = List.of(() -> {
            freeTransports.flush();
            freeTransportRequests.closePending(id, FreeTransportRequestStatus.PENDING,
                    FreeTransportRequestStatus.CLOSED, now);
        });
        return new Removal(true, transport.getDriver(), transport.getStatus().name(), close);
    }

    private AdminListingResponse single(ListingType type, UUID id) {
        var filter = new AdminListingQueryRepository.Filter(type, id, null, null, null, null);
        List<AdminListingQueryRepository.Row> rows = listings.find(filter, OffsetDateTime.now(), LocalDate.now(BISHKEK), 1, 0);
        if (rows.isEmpty()) throw OfferMapper.notFound();
        return responses(rows).get(0);
    }

    private List<AdminListingResponse> responses(List<AdminListingQueryRepository.Row> rows) {
        Set<UUID> restricted = restrictions.restrictedAmong(rows.stream().map(AdminListingQueryRepository.Row::authorId).toList());
        return rows.stream().map(row -> {
            boolean authorRestricted = restricted.contains(row.authorId());
            boolean removed = row.removedAt() != null;
            return new AdminListingResponse(row.type(), row.id(), new UserSummaryResponse(row.authorId(), row.authorName()),
                    row.status(), row.from(), row.to(), toBishkek(row.departureAt()), row.date(),
                    toBishkek(row.createdAt()), row.active(), removed, toBishkek(row.removedAt()), row.removalReason(),
                    authorRestricted, row.active() && !removed && !authorRestricted, link(row.type(), row.id()));
        }).toList();
    }

    private static String escape(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private record Removal(boolean changed, User author, String status, List<Runnable> closePending) {
        static Removal unchanged(User author) {
            return new Removal(false, author, null, List.of());
        }
    }
}
