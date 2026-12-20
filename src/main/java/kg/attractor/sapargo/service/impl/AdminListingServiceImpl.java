package kg.attractor.sapargo.service.impl;

import org.jspecify.annotations.Nullable;
import kg.attractor.sapargo.dto.AdminListingResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.dto.UserSummaryResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.AdminAction;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import kg.attractor.sapargo.models.enums.ListingType;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.repository.AdminListingQueryRepository;
import kg.attractor.sapargo.service.AdminActionService;
import kg.attractor.sapargo.service.AdminListingService;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.moderation.*;
import static kg.attractor.sapargo.service.moderation.ModerationMapper.*;
import kg.attractor.sapargo.service.StatusHistoryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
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
    private final TripModerationService trips;
    private final CargoModerationService cargo;
    private final ParcelModerationService parcels;
    private final RideModerationService rides;
    private final FreeTransportModerationService freeTransports;
    private final StatusHistoryService history;
    private final RestrictionService restrictions;
    private final AdminActionService actions;
    private final NotificationService notifications;
    private final UserService users;
    private final PromotionService promotions;

    private final PassengerRequestRepository passengerEvents;
    private final ParcelRequestRepository tripParcelEvents;
    private final CargoOfferRepository cargoEvents;
    private final ParcelOfferRepository parcelEvents;
    private final RideOfferRepository rideEvents;
    private final FreeTransportRequestRepository freeEvents;

    public AdminListingServiceImpl(AdminListingQueryRepository listings,
            TripModerationService trips,
            CargoModerationService cargo,
            ParcelModerationService parcels,
            RideModerationService rides,
            FreeTransportModerationService freeTransports,
            StatusHistoryService history,
            RestrictionService restrictions,
            AdminActionService actions,
            NotificationService notifications,
            UserService users, PromotionService promotions,
                                   @Nullable PassengerRequestRepository passengerEvents,
                                   @Nullable ParcelRequestRepository tripParcelEvents,
                                   @Nullable CargoOfferRepository cargoEvents,
                                   @Nullable ParcelOfferRepository parcelEvents,
                                   @Nullable RideOfferRepository rideEvents,
                                   @Nullable FreeTransportRequestRepository freeEvents) {
        this.passengerEvents = passengerEvents;
        this.tripParcelEvents = tripParcelEvents;
        this.cargoEvents = cargoEvents;
        this.parcelEvents = parcelEvents;
        this.rideEvents = rideEvents;
        this.freeEvents = freeEvents;
        this.promotions = promotions;
        this.listings = listings;
        this.trips = trips;
        this.cargo = cargo;
        this.parcels = parcels;
        this.rides = rides;
        this.freeTransports = freeTransports;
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
        String normalized = PublicIdRepository.normalize(text);
        String publicId = normalized != null && normalized.matches("SGO[A-Z0-9]{8}") ? normalized : null;
        var filter = new AdminListingQueryRepository.Filter(type, null, authorId, statusFilter, removed,
                text == null || publicId != null ? null : "%" + escape(text.toLowerCase(Locale.ROOT)) + "%", publicId);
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
        ListingRemoval removal = switch (type) {
            case TRIP -> trips.remove(id, reason, now);
            case CARGO, ANIMALS -> cargo.remove(type, id, reason, now);
            case PARCEL_ORDER -> parcels.remove(id, reason, now);
            case RIDE_REQUEST -> rides.remove(id, reason, now);
            case FREE_TRANSPORT -> freeTransports.remove(id, reason, now);
        };
        if (removal.changed()) {
            promotions.listingRemoved(type, id, admin.getId());
            Map<String, Object> changes = new LinkedHashMap<>();
            changes.put("removed", Map.of("from", false, "to", true));
            changes.put("status", removal.status());
            changes.put("closedPending", removal.closePending().size());
            AdminAction action = actions.record(admin, AdminActionType.LISTING_REMOVED, AdminTargetType.LISTING,
                    type.name(), id, removal.author().getId(), reason, changes);
            history.attachAdminAction(action.getId());
            notifyPendingForRemoval(type, id, admin);
            removal.closePending().forEach(Runnable::run);
            history.flush();
            notifications.listingRemoved(removal.author(), action, link(type, id));
        }
        return findById(type, id);
    }

    private void notifyPendingForRemoval(ListingType type, UUID id, User admin) {
        String url = link(type, id);
        if (type == ListingType.TRIP && passengerEvents != null && tripParcelEvents != null) {
            for (var request : passengerEvents.findByTrip_IdAndStatusIn(id,
                    List.of(PassengerRequestStatus.PENDING))) {
                notifications.send(request.getPassenger(), admin, NotificationType.REQUEST_CLOSED,
                        "PASSENGER_REQUEST", request.getId(), url, "listing_withdrawn");
            }
            for (var request : tripParcelEvents.findByTrip_IdAndStatusIn(id,
                    List.of(ParcelRequestStatus.WAITING_PRICE, ParcelRequestStatus.PRICE_OFFERED))) {
                notifications.send(request.getSender(), admin, NotificationType.REQUEST_CLOSED,
                        "PARCEL_REQUEST", request.getId(), url, "listing_withdrawn");
            }
        } else if ((type == ListingType.CARGO || type == ListingType.ANIMALS) && cargoEvents != null) {
            for (var offer : cargoEvents.findByCargoRequest_IdAndStatus(id, CargoOfferStatus.PENDING)) {
                notifications.send(offer.getVehicle().getOwner(), admin, NotificationType.OFFER_NOT_SELECTED,
                        "CARGO_OFFER", offer.getId(), url, "listing_withdrawn");
            }
        } else if (type == ListingType.PARCEL_ORDER && parcelEvents != null) {
            for (var offer : parcelEvents.findByParcelOrder_IdAndStatus(id, ParcelOfferStatus.PENDING)) {
                notifications.send(offer.getVehicle().getOwner(), admin, NotificationType.OFFER_NOT_SELECTED,
                        "PARCEL_OFFER", offer.getId(), url, "listing_withdrawn");
            }
        } else if (type == ListingType.RIDE_REQUEST && rideEvents != null) {
            for (var offer : rideEvents.findByRideRequestIdAndStatus(id, RideOfferStatus.PENDING)) {
                notifications.send(offer.getDriver(), admin, NotificationType.OFFER_NOT_SELECTED,
                        "RIDE_OFFER", offer.getId(), url, "listing_withdrawn");
            }
        } else if (type == ListingType.FREE_TRANSPORT && freeEvents != null) {
            for (var request : freeEvents.findByFreeTransport_IdAndStatus(id, FreeTransportRequestStatus.PENDING)) {
                notifications.send(request.getClient(), admin, NotificationType.REQUEST_CLOSED,
                        "FREE_TRANSPORT_REQUEST", request.getId(), url, "listing_withdrawn");
            }
        }
    }

    @Override
    public AdminListingResponse findById(ListingType type, UUID id) {
        var filter = new AdminListingQueryRepository.Filter(type, id, null, null, null, null, null);
        List<AdminListingQueryRepository.Row> rows = listings.find(filter, OffsetDateTime.now(), LocalDate.now(BISHKEK), 1, 0);
        if (rows.isEmpty()) throw OfferMapper.notFound();
        return responses(rows).get(0);
    }

    private List<AdminListingResponse> responses(List<AdminListingQueryRepository.Row> rows) {
        Set<UUID> restricted = restrictions.restrictedAmong(rows.stream().map(AdminListingQueryRepository.Row::authorId).toList());
        return rows.stream().map(row -> {
            boolean authorRestricted = restricted.contains(row.authorId());
            boolean removed = row.removedAt() != null;
            return new AdminListingResponse(row.type(), row.id(), row.publicId(), new UserSummaryResponse(row.authorId(), row.authorName()),
                    row.status(), row.from(), row.to(), toBishkek(row.departureAt()), row.date(),
                    toBishkek(row.createdAt()), row.active(), removed, toBishkek(row.removedAt()), row.removalReason(),
                    authorRestricted, row.active() && !removed && !authorRestricted, link(row.type(), row.id()), row.price(),
                    row.hasSeparateParcelPrice(), row.parcelPrice());
        }).toList();
    }

    private static String escape(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

}
