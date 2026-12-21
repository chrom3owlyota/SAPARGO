package kg.attractor.sapargo.service.impl;

import org.jspecify.annotations.Nullable;
import kg.attractor.sapargo.service.DriverBalanceService;
import kg.attractor.sapargo.models.enums.OrderType;

import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.DateLimit;
import kg.attractor.sapargo.models.enums.NotificationType;
import org.springframework.beans.factory.annotation.Autowired;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.ParcelOffer;
import kg.attractor.sapargo.models.ParcelOrder;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.VehicleSnapshot;
import kg.attractor.sapargo.models.enums.ParcelOfferStatus;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import kg.attractor.sapargo.repository.ParcelOfferRepository;
import kg.attractor.sapargo.repository.ParcelOrderRepository;
import kg.attractor.sapargo.service.VehicleService;
import kg.attractor.sapargo.service.ParcelOfferService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.*;

@Service
public class ParcelOfferServiceImpl implements ParcelOfferService {
    private final NotificationService eventNotifications;

    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final EnumSet<ParcelOfferStatus> ACTIVE_STATUSES =
            EnumSet.of(ParcelOfferStatus.PENDING, ParcelOfferStatus.ACCEPTED);

    private final ParcelOfferRepository offers;
    private final ParcelOrderRepository orders;
    private final VehicleService vehicles;
    private final UserService users;
    private final DriverBalanceService balances;
    private final RestrictionService restrictions;
    private final Clock clock;

    @Autowired
    public ParcelOfferServiceImpl(ParcelOfferRepository offers, ParcelOrderRepository orders,
                                  VehicleService vehicles, UserService users, RestrictionService restrictions, DriverBalanceService balances,
                                  @Nullable NotificationService eventNotifications) {
        this(offers, orders, vehicles, users, restrictions, balances, Clock.systemUTC(), eventNotifications);
    }

    ParcelOfferServiceImpl(ParcelOfferRepository offers, ParcelOrderRepository orders,
                           VehicleService vehicles, UserService users, RestrictionService restrictions, DriverBalanceService balances,
                           Clock clock,
                           @Nullable NotificationService eventNotifications) {
        this.eventNotifications = eventNotifications;
        this.offers = offers;
        this.orders = orders;
        this.vehicles = vehicles;
        this.users = users;
        this.balances = balances;
        this.restrictions = restrictions;
        this.clock = clock;
    }

    @Override
    @Transactional
    public ParcelOfferResponse create(UUID parcelOrderId, ParcelOfferCreateRequest request) {
        User driver = users.getCurrentUser();
        restrictions.requireCanAct(driver);
        ParcelOrder order = orders.findByIdForUpdate(parcelOrderId).orElseThrow(OfferMapper::notFound);
        if (isAuthor(order, driver)) throw new ApiException(HttpStatus.FORBIDDEN, "self_request");
        if (!hasPhone(driver)) throw conflict("phone_required");
        Vehicle vehicle = vehicles.findUsableByOwnerIdForUpdate(driver.getId());
        if (!acceptsOffers(order) || restrictions.isRestricted(order.getSender().getId())) {
            throw conflict("publication_closed");
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        OffsetDateTime pickupAt = request.pickupAt();
        if (pickupAt == null || !pickupAt.isAfter(now)
                || pickupAt.atZoneSameInstant(BISHKEK).toLocalDate().isAfter(order.getDeliveryDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed",
                    java.util.Map.of("pickupAt", "invalid"));
        }
        DateLimit.check("pickupAt", pickupAt, now);
        if (offers.existsByParcelOrder_IdAndVehicle_Owner_IdAndStatusIn(parcelOrderId, driver.getId(), ACTIVE_STATUSES)) {
            throw conflict("duplicate_offer");
        }
        if (offers.existsByParcelOrder_IdAndVehicle_Owner_IdAndStatusIn(parcelOrderId, driver.getId(),
                EnumSet.of(ParcelOfferStatus.REJECTED))) {
            throw conflict("offer_rejected");
        }

        restrictions.requireDriverAvailable(driver);
        ParcelOffer offer = new ParcelOffer();
        offer.setParcelOrder(order);
        offer.setVehicle(vehicle);
        offer.setVehicleSnapshot(VehicleSnapshot.from(vehicle));
        request.requireValidPrices();
        offer.setPrice(money(request.price()));
        offer.setPickupAt(pickupAt);
        offer.setComment(trimToNull(request.comment()));
        offer.setStatus(ParcelOfferStatus.PENDING);
        ParcelOfferResponse result = response(offers.saveAndFlush(offer));
        if (eventNotifications != null) eventNotifications.send(order.getSender(), driver,
                NotificationType.OFFER_RECEIVED, "PARCEL_OFFER", offer.getId(),
                "/details.html?type=parcel&id=" + order.getId(), null);
        return result;
    }

    @Override
    @Transactional
    public PageResponse<ParcelOfferResponse> findByParcelOrder(UUID parcelOrderId, int page, int size) {
        User user = users.getCurrentUser();
        ParcelOrder order = orders.findById(parcelOrderId).orElseThrow(OfferMapper::notFound);
        if (!isAuthor(order, user)) throw forbidden();
        var pageable = pageRequest(page, size);
        Page<ParcelOffer> result = offers.findByParcelOrder_Id(parcelOrderId, pageable);
        return toPage(result, this::response);
    }

    @Override
    @Transactional
    public PageResponse<ParcelOfferResponse> findMine(MyScope scope, int page, int size) {
        User user = users.getCurrentUser();
        var pageable = pageRequest(page, size);
        Page<ParcelOffer> result;
        if (scope == null) {
            result = offers.findByVehicle_Owner_Id(user.getId(), pageable);
        } else if (scope == MyScope.ACTIVE) {
            result = offers.findActiveByOwner(user.getId(), ParcelOfferStatus.PENDING,
                    ParcelOfferStatus.ACCEPTED, ParcelOrderStatus.DRIVER_SELECTED, pageable);
        } else {
            result = offers.findHistoryByOwner(user.getId(), ParcelOfferStatus.PENDING,
                    ParcelOfferStatus.ACCEPTED, ParcelOrderStatus.DRIVER_SELECTED, pageable);
        }
        return toPage(result, this::response);
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public ParcelOfferResponse findById(UUID id) {
        User user = users.getCurrentUser();
        ParcelOffer offer = offers.findById(id).orElseThrow(OfferMapper::notFound);
        if (!isParticipant(offer, user)) throw notFound();
        return response(offer);
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public ParcelOfferResponse accept(UUID id) {
        User sender = users.getCurrentUser();
        ParcelOffer offer = loadForChange(id);
        ParcelOrder order = offer.getParcelOrder();
        if (!isAuthor(order, sender)) throw forbidden();

        if (offer.getStatus() == ParcelOfferStatus.ACCEPTED) return response(offer);
        restrictions.requireCanAct(sender);
        if (order.getStatus() == ParcelOrderStatus.DRIVER_SELECTED) throw conflict("parcel_driver_already_selected");
        if (!acceptsOffers(order)) {
            closePendingForExpiredOrder(order, offer);
            throw conflict("publication_closed");
        }
        if (offer.getStatus() != ParcelOfferStatus.PENDING) throw conflict("invalid_state");
        restrictions.requireAvailable(offer.getVehicle().getOwner());

        Vehicle vehicle = vehicles.findUsableByOwnerIdForUpdate(offer.getVehicle().getOwner().getId());
        restrictions.requireDriverAvailable(vehicle.getOwner());
        offer.setVehicleSnapshot(VehicleSnapshot.from(vehicle));
        offer.setStatus(ParcelOfferStatus.ACCEPTED);
        order.setStatus(ParcelOrderStatus.DRIVER_SELECTED);
        for (ParcelOffer other : offers.findByParcelOrder_IdAndStatus(order.getId(), ParcelOfferStatus.PENDING)) {
            if (!other.getId().equals(offer.getId())) {
                other.setStatus(ParcelOfferStatus.NOT_SELECTED);
                if (eventNotifications != null) eventNotifications.send(other.getVehicle().getOwner(), sender,
                        NotificationType.OFFER_NOT_SELECTED, "PARCEL_OFFER", other.getId(),
                        "/details.html?type=parcel&id=" + order.getId(), "other_selected");
            }
        }
        offers.flush();
        if (eventNotifications != null) eventNotifications.send(offer.getVehicle().getOwner(), sender,
                NotificationType.OFFER_ACCEPTED, "PARCEL_OFFER", offer.getId(),
                "/details.html?type=parcel&id=" + order.getId(), null);
        return response(offer);
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public ParcelOfferResponse withdraw(UUID id) {
        User driver = users.getCurrentUser();
        ParcelOffer offer = loadForChange(id);
        if (!isOfferDriver(offer, driver)) throw forbidden();
        if (offer.getStatus() == ParcelOfferStatus.WITHDRAWN) return response(offer);
        if (offer.getStatus() != ParcelOfferStatus.PENDING) throw conflict("invalid_state");
        if (!acceptsOffers(offer.getParcelOrder())) {
            closePendingForExpiredOrder(offer.getParcelOrder(), offer);
            throw conflict("publication_closed");
        }
        offer.setStatus(ParcelOfferStatus.WITHDRAWN);
        return response(offers.saveAndFlush(offer));
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public ParcelOfferResponse reject(UUID id) {
        User sender = users.getCurrentUser();
        ParcelOffer offer = loadForChange(id);
        ParcelOrder order = offer.getParcelOrder();
        if (!isAuthor(order, sender)) throw forbidden();
        if (offer.getStatus() == ParcelOfferStatus.REJECTED) return response(offer);
        if (offer.getStatus() != ParcelOfferStatus.PENDING) throw conflict("invalid_state");
        if (!acceptsOffers(order)) {
            closePendingForExpiredOrder(order, offer);
            throw conflict("publication_closed");
        }
        offer.setStatus(ParcelOfferStatus.REJECTED);
        offers.flush();
        if (eventNotifications != null) eventNotifications.send(offer.getVehicle().getOwner(), sender,
                NotificationType.OFFER_REJECTED, "PARCEL_OFFER", offer.getId(),
                "/details.html?type=parcel&id=" + order.getId(), null);
        return response(offer);
    }

    @Override
    @Transactional
    public ParcelOfferResponse complete(UUID parcelOrderId) {
        User driver = users.getCurrentUser();
        ParcelOrder order = orders.findByIdForUpdate(parcelOrderId).orElseThrow(OfferMapper::notFound);
        ParcelOffer selected = offers.findByParcelOrder_IdAndStatus(order.getId(), ParcelOfferStatus.ACCEPTED)
                .stream().findFirst().orElseThrow(OfferMapper::notFound);
        if (!isOfferDriver(selected, driver)) throw forbidden();
        if (order.getStatus() == ParcelOrderStatus.COMPLETED) return response(selected);
        if (order.getStatus() != ParcelOrderStatus.DRIVER_SELECTED) throw conflict("invalid_state");
        OfferMapper.requireDeparted(selected.getPickupAt(), OffsetDateTime.now(clock));
        balances.charge(driver, OrderType.PARCEL_ORDER, order.getId(),
                balances.vehicleType(selected.getVehicleSnapshot(), selected.getVehicle()), selected.getPrice(),
                "/details.html?type=parcel&id=" + order.getId());
        order.setStatus(ParcelOrderStatus.COMPLETED);
        offers.flush();
        if (eventNotifications != null) eventNotifications.send(order.getSender(), driver,
                NotificationType.ORDER_COMPLETED, "PARCEL_ORDER", order.getId(),
                "/details.html?type=parcel&id=" + order.getId(), null);
        return response(selected);
    }

    @Override
    @Transactional(readOnly = true)
    public TransportContactsResponse getContacts(UUID id) {
        User user = users.getCurrentUser();
        ParcelOffer offer = offers.findById(id).orElseThrow(OfferMapper::notFound);
        if (!isParticipant(offer, user)) throw notFound();
        ParcelOrderStatus orderStatus = offer.getParcelOrder().getStatus();
        if (offer.getStatus() != ParcelOfferStatus.ACCEPTED
                || (orderStatus != ParcelOrderStatus.DRIVER_SELECTED && orderStatus != ParcelOrderStatus.COMPLETED)) {
            throw conflict("contacts_unavailable");
        }
        return toContacts(offer.getParcelOrder().getSender(), offer.getVehicle().getOwner(), offer.getVehicle(), offer.getVehicleSnapshot())
                .withClientPreference(offer.getParcelOrder().getContactMethod(), offer.getParcelOrder().getTelegramContact());
    }

    private ParcelOfferResponse response(ParcelOffer offer) {
        return new ParcelOfferResponse(offer.getId(), offer.getParcelOrder().getId(),
                OfferMapper.toSummary(offer.getVehicle().getOwner()), OfferMapper.toPublicVehicle(offer.getVehicle(), offer.getVehicleSnapshot()),
                money(offer.getPrice()), OfferMapper.toBishkek(offer.getPickupAt()), offer.getComment(), offer.getStatus(),
                OfferMapper.toBishkek(offer.getCreatedAt()), OfferMapper.toBishkek(offer.getUpdatedAt()));
    }

    private ParcelOffer loadForChange(UUID id) {
        UUID orderId = offers.findParcelOrderIdById(id).orElseThrow(OfferMapper::notFound);
        orders.findByIdForUpdate(orderId).orElseThrow(OfferMapper::notFound);
        return offers.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
    }

    private void closeExpiredOffers() {
        offers.closeExpired(ParcelOfferStatus.PENDING, ParcelOfferStatus.NOT_SELECTED,
                ParcelOrderStatus.OPEN, LocalDate.now(clock.withZone(BISHKEK)));
    }

    private void closePendingForExpiredOrder(ParcelOrder order, ParcelOffer current) {
        if (order.getStatus() != ParcelOrderStatus.OPEN
                || !order.getDeliveryDate().isBefore(LocalDate.now(clock.withZone(BISHKEK)))) return;
        current.setStatus(ParcelOfferStatus.NOT_SELECTED);
        if (eventNotifications != null) eventNotifications.send(current.getVehicle().getOwner(), null,
                NotificationType.OFFER_NOT_SELECTED, "PARCEL_OFFER", current.getId(),
                "/details.html?type=parcel&id=" + order.getId(), "expired");
        for (ParcelOffer other : offers.findByParcelOrder_IdAndStatus(order.getId(), ParcelOfferStatus.PENDING)) {
            other.setStatus(ParcelOfferStatus.NOT_SELECTED);
            if (eventNotifications != null) eventNotifications.send(other.getVehicle().getOwner(), null,
                    NotificationType.OFFER_NOT_SELECTED, "PARCEL_OFFER", other.getId(),
                    "/details.html?type=parcel&id=" + order.getId(), "expired");
        }
        offers.flush();
    }

    private boolean acceptsOffers(ParcelOrder order) {
        return order.getStatus() == ParcelOrderStatus.OPEN && order.getRemovedAt() == null
                && !order.getDeliveryDate().isBefore(LocalDate.now(clock.withZone(BISHKEK)));
    }

    private static boolean isAuthor(ParcelOrder order, User user) {
        return order.getSender().getId().equals(user.getId());
    }

    private static boolean isOfferDriver(ParcelOffer offer, User user) {
        return offer.getVehicle().getOwner().getId().equals(user.getId());
    }

    private static boolean isParticipant(ParcelOffer offer, User user) {
        return isAuthor(offer.getParcelOrder(), user) || isOfferDriver(offer, user);
    }
}
