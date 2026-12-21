package kg.attractor.sapargo.service.impl;

import org.jspecify.annotations.Nullable;
import kg.attractor.sapargo.validation.PriceRules;
import kg.attractor.sapargo.models.enums.FreeTransportPriceUnit;

import java.math.BigDecimal;

import kg.attractor.sapargo.service.DriverBalanceService;
import kg.attractor.sapargo.models.enums.OrderType;

import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.DateLimit;
import kg.attractor.sapargo.models.enums.NotificationType;
import org.springframework.beans.factory.annotation.Autowired;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.FreeTransport;
import kg.attractor.sapargo.models.FreeTransportRequest;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.FreeTransportRequestStatus;
import kg.attractor.sapargo.models.enums.FreeTransportStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.FreeTransportRepository;
import kg.attractor.sapargo.repository.FreeTransportRequestRepository;
import kg.attractor.sapargo.service.VehicleService;
import kg.attractor.sapargo.service.FreeTransportRequestService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static kg.attractor.sapargo.models.enums.FreeTransportRequestStatus.*;
import static kg.attractor.sapargo.service.impl.OfferMapper.*;

@Service
@Transactional(readOnly = true)
public class FreeTransportRequestServiceImpl implements FreeTransportRequestService {
    private final NotificationService eventNotifications;
    private final CancellationService cancellations;

    private final FreeTransportRequestRepository requests;
    private final FreeTransportRepository transports;
    private final VehicleService vehicles;
    private final UserService users;
    private final DriverBalanceService balances;
    private final RestrictionService restrictions;
    private final Clock clock;

    @Autowired
    public FreeTransportRequestServiceImpl(FreeTransportRequestRepository requests,
                                           FreeTransportRepository transports, VehicleService vehicles, UserService users,
                                           RestrictionService restrictions, DriverBalanceService balances,
                                           @Nullable NotificationService eventNotifications,
                                           @Nullable CancellationService cancellations) {
        this(requests, transports, vehicles, users, restrictions, balances, Clock.systemUTC(), eventNotifications, cancellations);
    }

    FreeTransportRequestServiceImpl(FreeTransportRequestRepository requests,
                                    FreeTransportRepository transports, VehicleService vehicles, UserService users,
                                    RestrictionService restrictions, DriverBalanceService balances, Clock clock,
                                    @Nullable NotificationService eventNotifications,
                                    @Nullable CancellationService cancellations) {
        this.eventNotifications = eventNotifications;
        this.cancellations = cancellations;
        this.requests = requests;
        this.transports = transports;
        this.vehicles = vehicles;
        this.users = users;
        this.balances = balances;
        this.restrictions = restrictions;
        this.clock = clock;
    }

    @Override
    @Transactional
    public FreeTransportRequestResponse create(UUID transportId, FreeTransportRequestCreateRequest body) {
        User client = users.getCurrentUser();
        if (client.getRoles().stream().noneMatch(role -> role.getRoleName() == RoleName.CLIENT)) throw forbidden();
        restrictions.requireCanAct(client);
        if (!hasPhone(client)) throw conflict("phone_required");
        FreeTransport transport = transports.findByIdForUpdate(transportId).orElseThrow(OfferMapper::notFound);
        if (isDriver(transport, client)) throw new ApiException(HttpStatus.FORBIDDEN, "self_request");
        OffsetDateTime now = now();
        ensureOpen(transport, now);
        if (restrictions.isRestricted(transport.getDriver().getId())) throw conflict("publication_closed");
        validate(body, transport, now);
        for (FreeTransportRequest previous : requests.findByFreeTransport_IdAndClient_IdAndStatusIn(
                transportId, client.getId(), List.of(PENDING, ACCEPTED))) {
            if (previous.getStatus() == ACCEPTED || effectiveStatus(previous, now) == PENDING) {
                throw conflict("duplicate_request");
            }
            previous.setStatus(CLOSED);
            if (eventNotifications != null) eventNotifications.send(client, null,
                    NotificationType.REQUEST_CLOSED, "FREE_TRANSPORT_REQUEST", previous.getId(),
                    "/details.html?type=free-transport&id=" + transportId, "expired");
        }
        requests.flush();

        FreeTransportRequest request = new FreeTransportRequest();
        request.setFreeTransport(transport);
        request.setClient(client);
        request.setDate(body.date());
        request.setDescription(body.description().trim());
        request.setSize(ItemSizes.read(body.size()));
        request.setRecipient(DeliveryRecipients.create(client, body.recipient()));
        request.setComment(trimToNull(body.comment()));
        FreeTransportRequestResponse result = response(requests.saveAndFlush(request), now);
        if (eventNotifications != null) eventNotifications.send(transport.getDriver(), client,
                NotificationType.REQUEST_RECEIVED, "FREE_TRANSPORT_REQUEST", request.getId(),
                "/details.html?type=free-transport&id=" + transport.getId(), null);
        return result;
    }

    @Override
    public PageResponse<FreeTransportRequestResponse> findByTransport(UUID transportId, int page, int size) {
        var pageable = pageRequest(page, size);
        FreeTransport transport = transports.findById(transportId).orElseThrow(OfferMapper::notFound);
        if (!isDriver(transport, users.getCurrentUser())) throw forbidden();
        OffsetDateTime now = now();
        Specification<FreeTransportRequest> filter = (root, query, cb) ->
                cb.equal(root.get("freeTransport").get("id"), transportId);
        return toPage(requests.findAll(filter, pageable), request -> response(request, now));
    }

    @Override
    public PageResponse<FreeTransportRequestResponse> findMine(MyScope scope, UUID transportId, int page, int size) {
        var pageable = pageRequest(page, size);
        UUID userId = users.getCurrentUser().getId();
        OffsetDateTime now = now();
        Specification<FreeTransportRequest> filter = (root, query, cb) -> cb.or(
                cb.equal(root.get("client").get("id"), userId),
                cb.equal(root.get("freeTransport").get("driver").get("id"), userId));
        if (transportId != null) filter = filter.and((root, query, cb) ->
                cb.equal(root.get("freeTransport").get("id"), transportId));
        if (scope == MyScope.ACTIVE) filter = filter.and(activeAt(now));
        if (scope == MyScope.HISTORY) filter = filter.and(Specification.not(activeAt(now)));
        return toPage(requests.findAll(filter, pageable), request -> response(request, now));
    }

    @Override
    @Transactional
    public FreeTransportRequestResponse accept(UUID id) {
        return accept(id, null);
    }

    @Override
    @Transactional
    public FreeTransportRequestResponse accept(UUID id, BigDecimal agreedPrice) {
        User driver = users.getCurrentUser();
        FreeTransportRequest request = loadForChange(id, driver);
        FreeTransport transport = request.getFreeTransport();
        if (!isDriver(transport, driver)) throw forbidden();
        vehicles.findUsableByOwnerIdForUpdate(driver.getId());
        OffsetDateTime now = now();
        if (request.getStatus() == ACCEPTED) return response(request, now);
        restrictions.requireCanAct(driver);
        ensurePending(request, now);
        ensureOpen(transport, now);
        if (!hasPhone(driver) || !hasPhone(request.getClient())) throw conflict("phone_required");
        restrictions.requireAvailable(request.getClient());
        restrictions.requireDriverAvailable(driver);
        request.setAgreedPrice(agreedPrice(transport, agreedPrice));
        request.setStatus(ACCEPTED);
        transport.setStatus(FreeTransportStatus.BOOKED);
        requests.saveAndFlush(request);
        for (FreeTransportRequest other : requests.findByFreeTransport_IdAndStatus(transport.getId(), PENDING)) {
            if (!other.getId().equals(request.getId())) {
                other.setStatus(CLOSED);
                if (eventNotifications != null) eventNotifications.send(other.getClient(), driver,
                        NotificationType.REQUEST_CLOSED, "FREE_TRANSPORT_REQUEST", other.getId(),
                        "/details.html?type=free-transport&id=" + transport.getId(), "other_selected");
            }
        }
        if (eventNotifications != null) eventNotifications.send(request.getClient(), driver,
                NotificationType.REQUEST_ACCEPTED, "FREE_TRANSPORT_REQUEST", request.getId(),
                "/details.html?type=free-transport&id=" + transport.getId(), null);
        return response(request, now);
    }

    @Override
    @Transactional
    public FreeTransportRequestResponse reject(UUID id) {
        User driver = users.getCurrentUser();
        FreeTransportRequest request = loadForChange(id, driver);
        if (!isDriver(request.getFreeTransport(), driver)) throw forbidden();
        OffsetDateTime now = now();
        if (request.getStatus() == REJECTED) return response(request, now);
        ensurePending(request, now);
        request.setStatus(REJECTED);
        FreeTransportRequestResponse result = response(requests.saveAndFlush(request), now);
        if (eventNotifications != null) eventNotifications.send(request.getClient(), driver,
                NotificationType.REQUEST_REJECTED, "FREE_TRANSPORT_REQUEST", request.getId(),
                "/details.html?type=free-transport&id=" + request.getFreeTransport().getId(), null);
        return result;
    }

    @Override
    @Transactional
    public FreeTransportRequestResponse cancel(UUID id) {
        FreeTransportRequest request = loadForChange(id, users.getCurrentUser());
        OffsetDateTime now = now();
        if (request.getStatus() == CANCELLED) return response(request, now);
        FreeTransportRequestStatus status = effectiveStatus(request, now);
        if (status != PENDING && status != ACCEPTED) throw conflict("invalid_state");
        if (status == ACCEPTED) request.getFreeTransport().setStatus(FreeTransportStatus.WITHDRAWN);
        request.setStatus(CANCELLED);
        FreeTransportRequestResponse result = response(requests.saveAndFlush(request), now);
        if (status == ACCEPTED && cancellations != null) {
            User actor = users.getCurrentUser();
            cancellations.recordUser(OrderType.FREE_TRANSPORT, request.getId(), actor,
                    request.getClient().getId().equals(actor.getId()) ? RoleName.CLIENT : RoleName.DRIVER,
                    CancellationService.PARTICIPANT_CANCELLED);
        }
        if (status == ACCEPTED && eventNotifications != null) eventNotifications.send(
                request.getClient().getId().equals(users.getCurrentUser().getId())
                        ? request.getFreeTransport().getDriver() : request.getClient(), users.getCurrentUser(),
                NotificationType.ORDER_CANCELLED, "FREE_TRANSPORT_REQUEST", request.getId(),
                "/details.html?type=free-transport&id=" + request.getFreeTransport().getId(), null);
        return result;
    }

    @Override
    @Transactional
    public FreeTransportRequestResponse complete(UUID id) {
        return complete(id, null);
    }

    @Override
    @Transactional
    public FreeTransportRequestResponse complete(UUID id, BigDecimal totalPrice) {
        User driver = users.getCurrentUser();
        FreeTransportRequest request = loadForChange(id, driver);
        if (!isDriver(request.getFreeTransport(), driver)) throw forbidden();
        OffsetDateTime now = now();
        if (request.getStatus() == COMPLETED) return response(request, now);
        if (request.getStatus() != ACCEPTED) throw conflict("invalid_state");
        FreeTransport transport = request.getFreeTransport();
        requireDeparted(startOf(request, transport), now);
        BigDecimal amount = request.getAgreedPrice() != null ? request.getAgreedPrice()
                : transport.getPriceUnit() == FreeTransportPriceUnit.PER_TRIP ? transport.getPrice() : totalPrice;
        if (amount == null) throw conflict("order_total_required");
        balances.charge(driver, OrderType.FREE_TRANSPORT, request.getId(),
                balances.vehicleType(transport.getVehicleSnapshot(), transport.getVehicle()), amount,
                "/details.html?type=free-transport&id=" + transport.getId() + "#request-" + request.getId());
        request.setStatus(COMPLETED);
        request.getFreeTransport().setStatus(FreeTransportStatus.COMPLETED);
        FreeTransportRequestResponse result = response(requests.saveAndFlush(request), now);
        if (eventNotifications != null) eventNotifications.send(request.getClient(), driver,
                NotificationType.ORDER_COMPLETED, "FREE_TRANSPORT_REQUEST", request.getId(),
                "/details.html?type=free-transport&id=" + request.getFreeTransport().getId(), null);
        return result;
    }

    @Override
    public TransportContactsResponse getContacts(UUID id) {
        FreeTransportRequest request = requests.findById(id).orElseThrow(OfferMapper::notFound);
        checkParticipant(request, users.getCurrentUser());
        if (request.getStatus() != ACCEPTED && request.getStatus() != COMPLETED) {
            throw conflict("contacts_unavailable");
        }
        FreeTransport transport = request.getFreeTransport();
        return toContacts(request.getClient(), transport.getDriver(), transport.getVehicle(), transport.getVehicleSnapshot())
                .withDriverPreference(transport.getContactMethod(), transport.getTelegramContact());
    }

    private FreeTransportRequest loadForChange(UUID id, User user) {
        UUID transportId = requests.findFreeTransportIdById(id).orElseThrow(OfferMapper::notFound);
        transports.findByIdForUpdate(transportId).orElseThrow(OfferMapper::notFound);
        FreeTransportRequest request = requests.findById(id).orElseThrow(OfferMapper::notFound);
        checkParticipant(request, user);
        return request;
    }

    private static void checkParticipant(FreeTransportRequest request, User user) {
        if (!request.getClient().getId().equals(user.getId()) && !isDriver(request.getFreeTransport(), user)) {
            throw notFound();
        }
    }

    private static boolean isDriver(FreeTransport transport, User user) {
        return transport.getDriver().getId().equals(user.getId());
    }

    private static void ensureOpen(FreeTransport transport, OffsetDateTime now) {
        if (transport.getStatus() != FreeTransportStatus.OPEN || !transport.getAvailableUntil().isAfter(now)
                || transport.getRemovedAt() != null || transport.getVehicle().isRestricted()) {
            throw conflict("publication_closed");
        }
    }

    private static BigDecimal agreedPrice(FreeTransport transport, BigDecimal agreedPrice) {
        if (transport.getPriceUnit() == FreeTransportPriceUnit.PER_TRIP && transport.getPrice() != null) {
            return transport.getPrice();
        }
        return PriceRules.agreedPrice(agreedPrice, PriceRules.FREIGHT);
    }

    private static OffsetDateTime startOf(FreeTransportRequest request, FreeTransport transport) {
        OffsetDateTime day = startOfDay(request.getDate());
        return transport.getAvailableFrom().isAfter(day) ? transport.getAvailableFrom() : day;
    }

    private static void ensurePending(FreeTransportRequest request, OffsetDateTime now) {
        if (effectiveStatus(request, now) != PENDING) throw conflict("invalid_state");
    }

    private static void validate(FreeTransportRequestCreateRequest body, FreeTransport transport, OffsetDateTime now) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (body.date() == null) errors.put("date", "required");
        else if (body.date().isBefore(today(now))) errors.put("date", "date_not_past");
        else if (DateLimit.tooFar(body.date(), now)) errors.put("date", DateLimit.TOO_FAR);
        else {
            try {
                OffsetDateTime start = body.date().atStartOfDay(BISHKEK).toOffsetDateTime();
                OffsetDateTime end = body.date().plusDays(1).atStartOfDay(BISHKEK).toOffsetDateTime();
                if (!transport.getAvailableFrom().isBefore(end) || !transport.getAvailableUntil().isAfter(start)) {
                    errors.put("date", "outside_availability");
                }
            } catch (DateTimeException exception) {
                errors.put("date", "invalid");
            }
        }
        if (body.description() == null || body.description().isBlank()) errors.put("description", "required");
        else if (body.description().length() > 1000) errors.put("description", "too_long");
        if (body.comment() != null && body.comment().length() > 1000) errors.put("comment", "too_long");
        if (!errors.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", errors);
    }

    private static Specification<FreeTransportRequest> activeAt(OffsetDateTime now) {
        return (root, query, cb) -> cb.or(cb.equal(root.get("status"), ACCEPTED),
                cb.and(cb.equal(root.get("status"), PENDING),
                        cb.equal(root.get("freeTransport").get("status"), FreeTransportStatus.OPEN),
                        cb.greaterThan(root.get("freeTransport").get("availableUntil"), now),
                        cb.greaterThanOrEqualTo(root.<LocalDate>get("date"), today(now))));
    }

    private static FreeTransportRequestStatus effectiveStatus(FreeTransportRequest request, OffsetDateTime now) {
        FreeTransport transport = request.getFreeTransport();
        if (request.getStatus() == PENDING && (transport.getStatus() != FreeTransportStatus.OPEN
                || !transport.getAvailableUntil().isAfter(now) || request.getDate().isBefore(today(now)))) return CLOSED;
        return request.getStatus();
    }

    private static LocalDate today(OffsetDateTime now) {
        return now.atZoneSameInstant(BISHKEK).toLocalDate();
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    private static FreeTransportRequestResponse response(FreeTransportRequest request, OffsetDateTime now) {
        return new FreeTransportRequestResponse(request.getId(), request.getPublicId(), request.getFreeTransport().getId(),
                toSummary(request.getClient()), request.getDate(), request.getDescription(), request.getComment(),
                effectiveStatus(request, now), toBishkek(request.getCreatedAt()), toBishkek(request.getUpdatedAt()),
                request.getAgreedPrice() == null ? null : money(request.getAgreedPrice()),
                !startOf(request, request.getFreeTransport()).isAfter(now), ItemSizes.view(request.getSize()));
    }
}