package kg.attractor.sapargo.service.impl;

import org.jspecify.annotations.Nullable;
import kg.attractor.sapargo.validation.PriceRules;
import kg.attractor.sapargo.validation.TelegramContacts;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.DateLimit;
import kg.attractor.sapargo.models.enums.NotificationType;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.FreeTransport;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.UserRestriction;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.VehicleSnapshot;
import kg.attractor.sapargo.models.enums.FreeTransportMode;
import kg.attractor.sapargo.models.enums.FreeTransportPriceUnit;
import kg.attractor.sapargo.models.enums.FreeTransportStatus;
import kg.attractor.sapargo.repository.FreeTransportRepository;
import kg.attractor.sapargo.repository.FreeTransportRequestRepository;
import kg.attractor.sapargo.models.enums.FreeTransportRequestStatus;
import kg.attractor.sapargo.service.VehicleService;
import kg.attractor.sapargo.service.FreeTransportService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.*;

@Service
@Transactional(readOnly = true)
public class FreeTransportServiceImpl implements FreeTransportService {
    private final NotificationService eventNotifications;

    private static final ZoneOffset BISHKEK_OFFSET = ZoneOffset.ofHours(6);

    private final FreeTransportRepository transports;
    private final VehicleService vehicles;
    private final UserService users;
    private final FreeTransportRequestRepository requests;
    private final RestrictionService restrictions;
    private final Clock clock;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    public FreeTransportServiceImpl(FreeTransportRepository transports, VehicleService vehicles,
                                    UserService users, FreeTransportRequestRepository requests,
                                    RestrictionService restrictions,
                                    @Nullable NotificationService eventNotifications) {
        this(transports, vehicles, users, requests, restrictions, Clock.systemUTC(), eventNotifications);
    }

    FreeTransportServiceImpl(FreeTransportRepository transports, VehicleService vehicles,
                             UserService users, FreeTransportRequestRepository requests,
                             RestrictionService restrictions, Clock clock,
                             @Nullable NotificationService eventNotifications) {
        this.eventNotifications = eventNotifications;
        this.transports = transports;
        this.vehicles = vehicles;
        this.users = users;
        this.requests = requests;
        this.restrictions = restrictions;
        this.clock = clock;
    }

    @Override
    @Transactional
    public FreeTransportResponse create(FreeTransportCreateRequest request) {
        User driver = users.getCurrentUser();
        restrictions.requireCanAct(driver);
        Vehicle vehicle = vehicles.findUsableByOwnerIdForUpdate(driver.getId());
        entityManager.refresh(vehicle);
        if (!hasPhone(driver)) throw conflict("phone_required");
        OffsetDateTime now = now();
        validate(request, now);

        FreeTransport transport = new FreeTransport();
        transport.setDriver(driver);
        transport.setVehicle(vehicle);
        transport.setVehicleSnapshot(VehicleSnapshot.from(vehicle));
        fill(transport, request);
        restrictions.requireDriverAvailable(driver);
        return response(transports.saveAndFlush(transport), now);
    }

    @Override
    @Transactional
    public FreeTransportResponse update(UUID id, FreeTransportCreateRequest request) {
        User driver = users.getCurrentUser();
        FreeTransport transport = transports.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (!transport.getDriver().getId().equals(driver.getId())) throw forbidden();
        restrictions.requireCanAct(driver);
        OffsetDateTime now = now();
        if (transport.getStatus() == FreeTransportStatus.BOOKED) throw conflict("publication_locked");
        if (!isActive(transport, now) || transport.getRemovedAt() != null) throw conflict("publication_closed");
        validate(request, now);
        fill(transport, request);
        return response(transports.saveAndFlush(transport), now);
    }

    private void fill(FreeTransport transport, FreeTransportCreateRequest request) {
        if (request.allowsPets() != null) transport.setAllowsPets(Boolean.TRUE.equals(request.allowsPets()));
        transport.setContactMethod(request.contactMethod());
        transport.setTelegramContact(TelegramContacts.forMethod(request.contactMethod(), request.telegramContact()));
        transport.setMode(request.mode());
        RoutePoints.requireDifferent(request.from(), request.to());
        transport.setFrom(location(request.from()));
        transport.setTo(location(request.to()));
        transport.setArea(location(request.area()));
        transport.setAvailableFrom(request.availableFrom());
        transport.setAvailableUntil(request.availableUntil());
        transport.setConditions(trimToNull(request.conditions()));
        transport.setPriceUnit(request.priceUnit());
        transport.setPrice(request.price() == null ? null : money(request.price()));
    }

    @Override
    public FreeTransportResponse findById(UUID id) {
        return response(transports.findById(id).orElseThrow(OfferMapper::notFound), now());
    }

    @Override
    public PageResponse<FreeTransportResponse> search(FreeTransportMode mode, String fromLocalityKey,
                                                      String toLocalityKey, String areaLocalityKey, LocalDate date, String vehicleType,
                                                      int page, int size) {
        return search(mode, fromLocalityKey, toLocalityKey, areaLocalityKey, date, vehicleType, null, null, page, size);
    }

    @Override
    public PageResponse<FreeTransportResponse> search(FreeTransportMode mode, String fromLocalityKey, String toLocalityKey, String areaLocalityKey,
                                                      LocalDate date, String vehicleType, Integer minSeats, BigDecimal maxPrice, int page, int size) {
        pageRequest(page, size);
        String fromKey = key(fromLocalityKey);
        String toKey = key(toLocalityKey);
        String areaKey = key(areaLocalityKey);
        boolean routeFilter = fromKey != null || toKey != null;
        if (areaKey != null && routeFilter || mode == FreeTransportMode.ROUTE && areaKey != null
                || mode == FreeTransportMode.AREA && routeFilter) {
            throw invalidRequest();
        }
        FreeTransportMode filterMode = mode != null ? mode
                : areaKey != null ? FreeTransportMode.AREA : routeFilter ? FreeTransportMode.ROUTE : null;
        OffsetDateTime now = now();
        DateLimit.check("date", date, now);
        if (date != null && date.isBefore(now.atZoneSameInstant(BISHKEK).toLocalDate())) {
            return new PageResponse<>(List.of(), page, size, 0);
        }

        Specification<FreeTransport> filter = activeAt(now).and(visibleAt(now));
        if (mode == null && routeFilter) {
            filter = filter.and(routeOrArea(fromKey, toKey));
        } else {
            if (filterMode != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("mode"), filterMode));
            if (fromKey != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("from").get("localityKey"), fromKey));
            if (toKey != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("to").get("localityKey"), toKey));
            if (areaKey != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("area").get("localityKey"), areaKey));
        }
        if (vehicleType != null) filter = filter.and((root, query, cb) -> cb.equal(
                cb.coalesce(root.get("vehicleSnapshot").get("type"), root.get("vehicle").get("type")), vehicleType));
        if (minSeats != null) filter = filter.and((root, query, cb) -> cb.ge(
                cb.coalesce(root.get("vehicleSnapshot").<Integer>get("passengerCapacity"),
                        root.get("vehicle").<Integer>get("passengerCapacity")), minSeats));
        if (maxPrice != null) filter = filter.and((root, query, cb) ->
                cb.or(cb.equal(root.get("priceUnit"), FreeTransportPriceUnit.NEGOTIABLE),
                        cb.le(root.<BigDecimal>get("price"), maxPrice)));
        if (date != null) {
            OffsetDateTime start;
            OffsetDateTime end;
            try {
                start = date.atStartOfDay(BISHKEK).toOffsetDateTime();
                end = date.plusDays(1).atStartOfDay(BISHKEK).toOffsetDateTime();
            } catch (DateTimeException exception) {
                throw invalidRequest();
            }
            filter = filter.and((root, query, cb) -> cb.and(
                    cb.lessThan(root.<OffsetDateTime>get("availableFrom"), end),
                    cb.greaterThan(root.<OffsetDateTime>get("availableUntil"), start)));
        }
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Order.desc("boosted"), Sort.Order.asc("availableFrom"), Sort.Order.asc("id")));
        return toPage(transports.findAll(filter, pageable), transport -> response(transport, now));
    }

    static Specification<FreeTransport> routeOrArea(String fromKey, String toKey) {
        String areaKey = fromKey == null ? toKey : toKey == null || toKey.equals(fromKey) ? fromKey : null;
        return (root, query, cb) -> {
            var route = cb.equal(root.get("mode"), FreeTransportMode.ROUTE);
            if (fromKey != null) route = cb.and(route, cb.equal(root.get("from").get("localityKey"), fromKey));
            if (toKey != null) route = cb.and(route, cb.equal(root.get("to").get("localityKey"), toKey));
            if (areaKey == null) return route;
            return cb.or(route, cb.and(cb.equal(root.get("mode"), FreeTransportMode.AREA),
                    cb.equal(root.get("area").get("localityKey"), areaKey)));
        };
    }

    @Override
    public PageResponse<FreeTransportResponse> findMine(MyScope scope, int page, int size) {
        var pageable = pageRequest(page, size);
        UUID driverId = users.getCurrentUser().getId();
        OffsetDateTime now = now();
        Specification<FreeTransport> filter = (root, query, cb) -> cb.equal(root.get("driver").get("id"), driverId);
        if (scope == MyScope.ACTIVE) filter = filter.and(activeAt(now));
        if (scope == MyScope.HISTORY) filter = filter.and((root, query, cb) -> cb.or(
                cb.notEqual(root.get("status"), FreeTransportStatus.OPEN),
                cb.lessThanOrEqualTo(root.<OffsetDateTime>get("availableUntil"), now)));
        return toPage(transports.findAll(filter, pageable), transport -> response(transport, now));
    }

    @Override
    public PageResponse<FreeTransportResponse> findByDriver(UUID driverId, int page, int size) {
        pageRequest(page, size);
        users.findById(driverId);
        OffsetDateTime now = now();
        Specification<FreeTransport> filter = activeAt(now).and(visibleAt(now)).and((root, query, cb) ->
                cb.equal(root.get("driver").get("id"), driverId));
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Order.asc("availableFrom"), Sort.Order.asc("id")));
        return toPage(transports.findAll(filter, pageable), transport -> response(transport, now));
    }

    @Override
    @Transactional
    public FreeTransportResponse withdraw(UUID id) {
        UUID driverId = users.getCurrentUser().getId();
        FreeTransport transport = transports.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (!transport.getDriver().getId().equals(driverId)) throw forbidden();
        OffsetDateTime now = now();
        if (transport.getStatus() == FreeTransportStatus.WITHDRAWN) return response(transport, now);
        if (!isActive(transport, now) && transport.getStatus() != FreeTransportStatus.BOOKED) {
            throw conflict("publication_closed");
        }
        transport.setStatus(FreeTransportStatus.WITHDRAWN);
        transports.flush();
        for (kg.attractor.sapargo.models.FreeTransportRequest pending :
                requests.findByFreeTransport_IdAndStatus(id, FreeTransportRequestStatus.PENDING)) {
            pending.setStatus(FreeTransportRequestStatus.CLOSED);
            if (eventNotifications != null) eventNotifications.send(pending.getClient(), users.getCurrentUser(),
                    NotificationType.REQUEST_CLOSED, "FREE_TRANSPORT_REQUEST", pending.getId(),
                    "/details.html?type=free-transport&id=" + id, "listing_withdrawn");
        }
        // Withdrawal hides the listing but preserves accepted orders and vehicle reservation.
        return response(transport, now);
    }

    private static void validate(FreeTransportCreateRequest request, OffsetDateTime now) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (request.mode() == null) errors.put("mode", "required");
        if (request.mode() == FreeTransportMode.ROUTE) {
            if (request.from() == null) errors.put("from", "required");
            if (request.to() == null) errors.put("to", "required");
            if (request.area() != null) errors.put("area", "invalid");
        } else if (request.mode() == FreeTransportMode.AREA) {
            if (request.area() == null) errors.put("area", "required");
            if (request.from() != null) errors.put("from", "invalid");
            if (request.to() != null) errors.put("to", "invalid");
        }
        validateTime("availableFrom", request.availableFrom(), errors);
        validateTime("availableUntil", request.availableUntil(), errors);
        if (request.availableFrom() != null && request.availableUntil() != null
                && !errors.containsKey("availableUntil")) {
            if (!request.availableUntil().isAfter(request.availableFrom())) errors.put("availableUntil", "invalid");
            else if (!request.availableUntil().isAfter(now)) errors.put("availableUntil", "must_be_future");
        }
        if (!errors.containsKey("availableFrom") && DateLimit.tooFar(request.availableFrom(), now)) {
            errors.put("availableFrom", DateLimit.TOO_FAR);
        }
        if (!errors.containsKey("availableUntil") && DateLimit.tooFar(request.availableUntil(), now)) {
            errors.put("availableUntil", DateLimit.TOO_FAR);
        }
        if (request.conditions() != null && request.conditions().length() > 1000) errors.put("conditions", "invalid_length");
        if (request.priceUnit() == null) errors.put("priceUnit", "required");
        else {
            var prices = new PriceRules();
            request.checkPrices(prices);
            errors.putAll(prices.errors());
        }
        if (!errors.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", errors);
    }

    private static void validateTime(String field, OffsetDateTime value, Map<String, String> errors) {
        if (value == null) errors.put(field, "required");
        else if (!value.getOffset().equals(BISHKEK_OFFSET)) errors.put(field, "invalid");
    }

    private static Specification<FreeTransport> activeAt(OffsetDateTime now) {
        return (root, query, cb) -> cb.and(cb.equal(root.get("status"), FreeTransportStatus.OPEN),
                cb.greaterThan(root.<OffsetDateTime>get("availableUntil"), now));
    }

    private static Specification<FreeTransport> visibleAt(OffsetDateTime now) {
        return (root, query, cb) -> {
            Subquery<UUID> restricted = query.subquery(UUID.class);
            Root<UserRestriction> restriction = restricted.from(UserRestriction.class);
            restricted.select(restriction.get("id")).where(
                    cb.equal(restriction.get("user"), root.get("driver")),
                    cb.isNull(restriction.get("liftedAt")),
                    cb.or(cb.isNull(restriction.get("endsAt")),
                            cb.greaterThan(restriction.<OffsetDateTime>get("endsAt"), now)));
            return cb.and(cb.isNull(root.get("removedAt")), cb.isNull(root.get("vehicle").get("restrictedAt")),
                    cb.not(cb.exists(restricted)));
        };
    }

    private static boolean isActive(FreeTransport transport, OffsetDateTime now) {
        return transport.getStatus() == FreeTransportStatus.OPEN && transport.getAvailableUntil().isAfter(now);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    private static String key(String value) {
        String key = trimToNull(value);
        if (key != null && key.length() > 100) throw invalidRequest();
        return key;
    }

    private static ApiException invalidRequest() {
        return new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
    }

    private static Location location(LocationRequest request) {
        if (request == null) return null;
        Location location = new Location();
        location.setLabel(request.label().trim());
        location.setLatitude(request.latitude());
        location.setLongitude(request.longitude());
        location.setLocalityKey(request.localityKey().trim());
        location.setLocalityName(request.localityName().trim());
        return location;
    }

    private static LocationResponse location(Location value) {
        return value == null ? null : new LocationResponse(value.getLabel(), value.getLatitude(),
                value.getLongitude(), value.getLocalityKey(), value.getLocalityName());
    }

    private static FreeTransportResponse response(FreeTransport transport, OffsetDateTime now) {
        return new FreeTransportResponse(transport.getId(), transport.getPublicId(), toSummary(transport.getDriver()),
                toPublicVehicle(transport.getVehicle(), transport.getVehicleSnapshot()), transport.getMode(), location(transport.getFrom()),
                location(transport.getTo()), location(transport.getArea()), toBishkek(transport.getAvailableFrom()),
                toBishkek(transport.getAvailableUntil()), transport.getConditions(), transport.getPriceUnit(),
                transport.getPrice() == null ? null : money(transport.getPrice()), transport.getStatus(),
                isActive(transport, now) && transport.getRemovedAt() == null && !transport.getVehicle().isRestricted(),
                toBishkek(transport.getCreatedAt()),
                toBishkek(transport.getUpdatedAt()), transport.getContactMethod(), transport.isAllowsPets());
    }
}