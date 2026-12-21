package kg.attractor.sapargo.service.impl;

import org.jspecify.annotations.Nullable;
import kg.attractor.sapargo.dto.AdminActionResponse;
import kg.attractor.sapargo.dto.AdminOrderResponse;
import kg.attractor.sapargo.dto.AdminOrderSummaryResponse;
import kg.attractor.sapargo.dto.AdminRestrictionResponse;
import kg.attractor.sapargo.dto.OrderHistoryResponse;
import kg.attractor.sapargo.dto.OrderParticipantResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.dto.StatusHistoryResponse;
import kg.attractor.sapargo.dto.UserSummaryResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.AdminAction;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.repository.AdminOrderQueryRepository;
import kg.attractor.sapargo.repository.PublicIdRepository;
import kg.attractor.sapargo.service.AdminActionService;
import kg.attractor.sapargo.service.AdminOrderService;
import kg.attractor.sapargo.service.AdminRestrictionService;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.OrderHistoryService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.moderation.*;
import static kg.attractor.sapargo.service.moderation.ModerationMapper.*;
import kg.attractor.sapargo.service.StatusHistoryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.conflict;
import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.trimToNull;

@Service
@Transactional(readOnly = true)
public class OrderModerationServiceImpl implements AdminOrderService, OrderHistoryService {
    private static final String CUSTOMER = "CUSTOMER";
    private static final String DRIVER = "DRIVER";

    private final AdminOrderQueryRepository orders;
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
    private final AdminRestrictionService adminRestrictions;

    private final CancellationService cancellations;

    public OrderModerationServiceImpl(AdminOrderQueryRepository orders,
                                      TripModerationService trips,
                                      CargoModerationService cargo,
                                      ParcelModerationService parcels,
                                      RideModerationService rides,
                                      FreeTransportModerationService freeTransports,
                                      StatusHistoryService history,
                                      RestrictionService restrictions,
                                      AdminActionService actions,
                                      NotificationService notifications,
                                      UserService users,
                                      AdminRestrictionService adminRestrictions,
                                      @Nullable CancellationService cancellations) {
        this.cancellations = cancellations;
        this.orders = orders;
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
        this.adminRestrictions = adminRestrictions;
    }

    @Override
    public PageResponse<AdminOrderSummaryResponse> search(OrderType type, String status, UUID participantId, String q,
                                                          int page, int size) {
        pageRequest(page, size);
        String statusFilter = trimToNull(status);
        String publicId = PublicIdRepository.normalize(q);
        if (publicId != null && publicId.length() > 100) throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        if (statusFilter != null && statusFilter.length() > 30) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        List<AdminOrderSummaryResponse> items = orders.find(type, statusFilter, participantId, publicId, size, (long) page * size)
                .stream().map(OrderModerationServiceImpl::summary).toList();
        return new PageResponse<>(items, page, size, orders.count(type, statusFilter, participantId, publicId));
    }

    @Override
    public AdminOrderResponse findById(OrderType type, UUID id) {
        return detail(load(type, id, false));
    }

    @Override
    @Transactional
    public AdminOrderResponse cancel(OrderType type, UUID id, ReasonRequest request) {
        User admin = users.getCurrentUser();
        ModeratedOrder order = load(type, id, true);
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
        history.flush();
        if (cancellations != null) cancellations.recordAdmin(type, id, admin, reason);
        notifications.orderCancelledByAdmin(List.of(order.customer(), order.driver()), action, order.link());
        return detail(load(type, id, false));
    }

    @Override
    public OrderHistoryResponse history(OrderType type, UUID id) {
        User user = users.getCurrentUser();
        ModeratedOrder order = load(type, id, false);
        if (!order.customer().getId().equals(user.getId()) && !order.driver().getId().equals(user.getId())) {
            throw OfferMapper.notFound();
        }
        Optional<AdminAction> cancellation = adminCancellation(order);
        return new OrderHistoryResponse(type, id, order.publicId(), order.status(),
                orders.complaintOrder(user.getId(), type, id).isPresent(), cancellation.isPresent(),
                cancellation.map(AdminAction::getReason).orElse(null), statusHistory(order));
    }

    @Override
    public PageResponse<AdminOrderSummaryResponse> complaintOrders(UUID participant, int page, int size) {
        pageRequest(page, size);
        var items = orders.complaintOrders(participant, size, (long) page * size).stream()
                .map(OrderModerationServiceImpl::summary).toList();
        return new PageResponse<>(items, page, size, orders.countComplaintOrders(participant));
    }

    @Override
    public AdminOrderSummaryResponse complaintOrder(UUID participant, OrderType type, UUID id) {
        return orders.complaintOrder(participant, type, id).map(OrderModerationServiceImpl::summary)
                .orElseThrow(OfferMapper::notFound);
    }

    private AdminOrderResponse detail(ModeratedOrder order) {
        OffsetDateTime now = OffsetDateTime.now();
        List<OrderParticipantResponse> participants = List.of(
                participant(CUSTOMER, order.customer(), now), participant(DRIVER, order.driver(), now));
        List<AdminActionResponse> adminActions = actions.forTarget(AdminTargetType.ORDER, order.type().name(), order.id());
        boolean cancellable = order.agreed() && adminCancellation(order).isEmpty() && blockedParticipant(order).isPresent();
        return new AdminOrderResponse(order.type(), order.id(), order.publicId(), order.status(), toBishkek(order.createdAt()),
                toBishkek(order.updatedAt()), order.conditions(), participants, statusHistory(order), adminActions,
                cancellable, order.link());
    }

    private OrderParticipantResponse participant(String role, User user, OffsetDateTime now) {
        List<AdminRestrictionResponse> active = restrictions.active(user.getId()).stream()
                .map(restriction -> adminRestrictions.toResponse(restriction, now)).toList();
        return new OrderParticipantResponse(role, user.getId(), user.getName(), user.getEmail(), user.getPhone(), active);
    }

    private List<StatusHistoryResponse> statusHistory(ModeratedOrder order) {
        return history.find(order.entities());
    }

    private Optional<AdminAction> adminCancellation(ModeratedOrder order) {
        return actions.findOrderCancellation(order.type(), order.id());
    }

    private Optional<User> blockedParticipant(ModeratedOrder order) {
        return List.of(order.customer(), order.driver()).stream()
                .filter(user -> restrictions.activeLogin(user.getId()).isPresent())
                .findFirst();
    }

    private ModeratedOrder load(OrderType type, UUID id, boolean lock) {
        return switch (type) {
            case PASSENGER -> trips.passenger(id, lock);
            case PARCEL -> trips.parcel(id, lock);
            case CARGO, ANIMALS -> cargo.cargo(type, id, lock);
            case PARCEL_ORDER -> parcels.parcelOrder(id, lock);
            case RIDE -> rides.ride(id, lock);
            case FREE_TRANSPORT -> freeTransports.freeTransport(id, lock);
        };
    }

    private static AdminOrderSummaryResponse summary(AdminOrderQueryRepository.Row row) {
        return new AdminOrderSummaryResponse(row.type(), row.id(), row.publicId(), row.status(),
                new UserSummaryResponse(row.customerId(), row.customerName()),
                new UserSummaryResponse(row.driverId(), row.driverName()), row.from(), row.to(),
                toBishkek(row.departureAt()), row.date(), price(row.price()), toBishkek(row.createdAt()),
                toBishkek(row.updatedAt()));
    }

}