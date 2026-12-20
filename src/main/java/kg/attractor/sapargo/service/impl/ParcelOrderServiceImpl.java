package kg.attractor.sapargo.service.impl;

import org.jspecify.annotations.Nullable;
import java.math.BigDecimal;
import kg.attractor.sapargo.validation.TelegramContacts;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.models.enums.NotificationType;
import org.springframework.beans.factory.annotation.Autowired;
import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.LocationResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ParcelOrderCreateRequest;
import kg.attractor.sapargo.dto.ParcelOrderResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.ParcelOrder;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.CatalogKind;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import kg.attractor.sapargo.repository.ParcelOrderRepository;
import kg.attractor.sapargo.repository.ParcelOfferRepository;
import kg.attractor.sapargo.models.ParcelOffer;
import kg.attractor.sapargo.models.enums.ParcelOfferStatus;
import kg.attractor.sapargo.service.CatalogService;
import kg.attractor.sapargo.service.DateLimit;
import kg.attractor.sapargo.service.ParcelOrderService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ParcelOrderServiceImpl implements ParcelOrderService {
    private final NotificationService eventNotifications;
    private final CancellationService cancellations;

    private final ParcelOrderRepository orders;
    private final UserService users;
    private final ParcelOfferRepository offers;
    private final RestrictionService restrictions;
    private final CatalogService catalog;

    @Autowired
    public ParcelOrderServiceImpl(ParcelOrderRepository orders, ParcelOfferRepository offers, UserService users,
                                  RestrictionService restrictions, CatalogService catalog,
                                  @Nullable NotificationService eventNotifications,
                                  @Nullable CancellationService cancellations) {
        this.eventNotifications = eventNotifications;
        this.cancellations = cancellations;
        this.orders = orders;
        this.offers = offers;
        this.users = users;
        this.restrictions = restrictions;
        this.catalog = catalog;
    }

    ParcelOrderServiceImpl(ParcelOrderRepository orders, UserService users, RestrictionService restrictions,
                           CatalogService catalog) {
        this(orders, null, users, restrictions, catalog, null, null);
    }

    @Override
    @Transactional
    public ParcelOrderResponse create(ParcelOrderCreateRequest request) {
        User sender = users.getCurrentUser();
        restrictions.requireCanAct(sender);
        if (!OfferMapper.hasPhone(sender)) {
            throw OfferMapper.conflict("phone_required");
        }
        LocalDate today = LocalDate.now(OfferMapper.BISHKEK);
        ParcelOrder order = new ParcelOrder();
        order.setSender(sender);
        fill(order, request, today);
        order.setRecipient(DeliveryRecipients.create(sender, request.recipient()));
        return toResponse(orders.saveAndFlush(order), today);
    }

    @Override
    @Transactional
    public ParcelOrderResponse update(UUID id, ParcelOrderCreateRequest request) {
        User sender = users.getCurrentUser();
        ParcelOrder order = orders.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (!order.getSender().getId().equals(sender.getId())) throw OfferMapper.forbidden();
        restrictions.requireCanAct(sender);
        LocalDate today = LocalDate.now(OfferMapper.BISHKEK);
        if (order.getStatus() == ParcelOrderStatus.DRIVER_SELECTED) throw OfferMapper.conflict("publication_locked");
        if (!isActive(order, today) || order.getRemovedAt() != null) throw OfferMapper.conflict("publication_closed");
        fill(order, request, today);
        return toResponse(orders.saveAndFlush(order), today);
    }

    private void fill(ParcelOrder order, ParcelOrderCreateRequest request, LocalDate today) {
        if (request.date() == null || request.date().isBefore(today)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("date", "invalid"));
        }
        DateLimit.check("date", request.date());
        if (request.time() != null && !request.date().atTime(request.time()).atZone(OfferMapper.BISHKEK)
                .isAfter(java.time.ZonedDateTime.now(OfferMapper.BISHKEK))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("time", "must_be_future"));
        }
        order.setContactMethod(request.contactMethod());
        order.setTelegramContact(TelegramContacts.forMethod(request.contactMethod(), request.telegramContact()));
        RoutePoints.requireDifferent(request.from(), request.to());
        order.setFrom(toLocation(request.from()));
        order.setTo(toLocation(request.to()));
        order.setCategory(catalog.requireActive(CatalogKind.PARCEL_CATEGORY, request.category(), "category"));
        order.setDescription(request.description().trim());
        order.setWeightKg(request.weightKg().setScale(3));
        if (ItemSizes.hasValues(request.size()) || Boolean.TRUE.equals(request.sizeChanged())) {
            var size = ItemSizes.read(request.size());
            order.setSize(size);
            order.setDimensions(ItemSizes.label(size));
        } else if (order.getId() == null || order.getSize() == null) {
            // A missing or empty legacy field during an unrelated edit must not erase the original.
            String text = OfferMapper.trimToNull(request.dimensions());
            if (text != null || order.getId() == null) order.setDimensions(text);
        }
        if (request.recipient() != null) order.setRecipient(DeliveryRecipients.create(order.getSender(), request.recipient()));
        order.setDeliveryDate(request.date());
        order.setDeliveryTime(request.time());
        request.requireValidPrices();
        order.setBudget(OfferMapper.optionalMoney(request.budget()));
        String vehicleType = request.vehicleType() == null || request.vehicleType().isBlank() ? null
                : request.vehicleType().trim();
        if (vehicleType != null && !vehicleType.equals(order.getVehicleType())) {
            catalog.requireActive(CatalogKind.VEHICLE_TYPE, vehicleType, "vehicleType");
        }
        order.setVehicleType(vehicleType);
    }

    @Override
    public ParcelOrderResponse findById(UUID id) {
        ParcelOrder order = orders.findById(id).orElseThrow(OfferMapper::notFound);
        return toResponse(order, LocalDate.now(OfferMapper.BISHKEK));
    }

    @Override
    public PageResponse<ParcelOrderResponse> search(String fromKey, String toKey, LocalDate date, int page, int size) {
        return search(fromKey, toKey, date, null, null, page, size);
    }

    @Override
    public PageResponse<ParcelOrderResponse> search(String fromKey, String toKey, LocalDate date,
                                                    String vehicleType, BigDecimal maxPrice, int page, int size) {
        OfferMapper.pageRequest(page, size);
        DateLimit.check("date", date);
        LocalDate today = LocalDate.now(OfferMapper.BISHKEK);
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Order.desc("boosted"), Sort.Order.asc("deliveryDate"), Sort.Order.asc("id")));
        return OfferMapper.toPage(orders.search(ParcelOrderStatus.OPEN, today,
                searchKey(fromKey), searchKey(toKey), date, vehicleType, maxPrice, pageable), order -> toResponse(order, today));
    }

    @Override
    public PageResponse<ParcelOrderResponse> findMine(int page, int size) {
        UUID senderId = users.getCurrentUser().getId();
        LocalDate today = LocalDate.now(OfferMapper.BISHKEK);
        return OfferMapper.toPage(orders.findBySender_Id(senderId, OfferMapper.pageRequest(page, size)),
                order -> toResponse(order, today));
    }

    @Override
    @Transactional
    public ParcelOrderResponse cancel(UUID id) {
        User actor = users.getCurrentUser();
        ParcelOrder order = orders.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        boolean isSender = order.getSender().getId().equals(actor.getId());
        ParcelOffer selected = offers == null ? null : offers.findByParcelOrder_IdAndStatus(
                order.getId(), ParcelOfferStatus.ACCEPTED).stream().findFirst().orElse(null);
        boolean isSelectedDriver = selected != null && selected.getVehicle().getOwner().getId().equals(actor.getId());
        if (!isSender && !isSelectedDriver) {
            throw OfferMapper.forbidden();
        }
        LocalDate today = LocalDate.now(OfferMapper.BISHKEK);
        if (order.getStatus() == ParcelOrderStatus.CANCELLED) {
            return toResponse(order, today);
        }
        if (order.getStatus() == ParcelOrderStatus.COMPLETED) {
            throw OfferMapper.conflict("invalid_state");
        }
        if (order.getStatus() == ParcelOrderStatus.OPEN && !isActive(order, today)) {
            throw OfferMapper.conflict("publication_closed");
        }
        order.setStatus(ParcelOrderStatus.CANCELLED);
        if (selected != null && cancellations != null) cancellations.recordUser(OrderType.PARCEL_ORDER, order.getId(),
                actor, isSender ? RoleName.CLIENT : RoleName.DRIVER, CancellationService.PARTICIPANT_CANCELLED);
        if (selected != null && eventNotifications != null) eventNotifications.send(
                isSender ? selected.getVehicle().getOwner() : order.getSender(), actor,
                NotificationType.ORDER_CANCELLED, "PARCEL_ORDER", order.getId(),
                "/details.html?type=parcel&id=" + order.getId(), null);
        if (offers != null) {
            for (ParcelOffer pending : offers.findByParcelOrder_IdAndStatus(order.getId(), ParcelOfferStatus.PENDING)) {
                pending.setStatus(ParcelOfferStatus.NOT_SELECTED);
                if (eventNotifications != null) eventNotifications.send(pending.getVehicle().getOwner(), actor,
                        NotificationType.OFFER_NOT_SELECTED, "PARCEL_OFFER", pending.getId(),
                        "/details.html?type=parcel&id=" + order.getId(), "listing_withdrawn");
            }
        }
        orders.flush();
        return toResponse(order, today);
    }

    private static boolean isActive(ParcelOrder order, LocalDate today) {
        return order.getStatus() == ParcelOrderStatus.OPEN && !order.getDeliveryDate().isBefore(today);
    }

    private static String searchKey(String value) {
        String key = OfferMapper.trimToNull(value);
        if (key != null && key.length() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        return key;
    }

    private static ParcelOrderResponse toResponse(ParcelOrder order, LocalDate today) {
        return new ParcelOrderResponse(order.getId(), order.getPublicId(), OfferMapper.toSummary(order.getSender()),
                toLocationResponse(order.getFrom()), toLocationResponse(order.getTo()), order.getCategory(),
                order.getDescription(), order.getWeightKg().setScale(3), order.getDimensions(),
                order.getDeliveryDate(), OfferMapper.optionalMoney(order.getBudget()), order.getStatus(),
                isActive(order, today) && order.getRemovedAt() == null, OfferMapper.toBishkek(order.getCreatedAt()),
                OfferMapper.toBishkek(order.getUpdatedAt()), order.getContactMethod(), order.getVehicleType(),
                order.getDeliveryTime(), ItemSizes.view(order.getSize()));
    }

    private static Location toLocation(LocationRequest request) {
        Location location = new Location();
        location.setLabel(request.label().trim());
        location.setLatitude(request.latitude());
        location.setLongitude(request.longitude());
        location.setLocalityKey(request.localityKey().trim());
        location.setLocalityName(request.localityName().trim());
        return location;
    }

    private static LocationResponse toLocationResponse(Location location) {
        return new LocationResponse(location.getLabel(), location.getLatitude(), location.getLongitude(),
                location.getLocalityKey(), location.getLocalityName());
    }
}
