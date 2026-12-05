package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AdminVehicleResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.AdminActionService;
import kg.attractor.sapargo.service.AdminVehicleService;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.conflict;
import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.toPage;
import static kg.attractor.sapargo.service.impl.OfferMapper.toSummary;
import static kg.attractor.sapargo.service.impl.OfferMapper.trimToNull;

@Service
@Transactional(readOnly = true)
public class AdminVehicleServiceImpl implements AdminVehicleService {
    private static final int MAX_QUERY_LENGTH = 100;
    private static final Set<String> STATUSES = Set.of("ACTIVE", "RESTRICTED");

    private final VehicleRepository vehicles;
    private final AdminActionService actions;
    private final UserService users;
    private final NotificationService notifications;

    public AdminVehicleServiceImpl(VehicleRepository vehicles, AdminActionService actions, UserService users,
                                   NotificationService notifications) {
        this.vehicles = vehicles;
        this.actions = actions;
        this.users = users;
        this.notifications = notifications;
    }

    @Override
    public PageResponse<AdminVehicleResponse> search(String query, String type, String status, int page, int size) {
        String text = trimToNull(query);
        String typeFilter = trimToNull(type);
        String statusFilter = trimToNull(status);
        if ((text != null && text.length() > MAX_QUERY_LENGTH)
                || (typeFilter != null && !typeFilter.matches("[A-Z][A-Z0-9_]{1,29}"))
                || (statusFilter != null && !STATUSES.contains(statusFilter))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        String lower = text == null ? "" : escape(text.toLowerCase(Locale.ROOT));
        String plate = text == null ? "" : "%" + lower.replaceAll("[\\s-]", "") + "%";
        String digits = text != null && text.matches("[+()0-9\\s-]+") ? text.replaceAll("[^0-9]", "") : "";
        return toPage(vehicles.searchForAdmin(text == null ? "" : "%" + lower + "%",
                text == null ? "" : "%" + escape(text) + "%", plate,
                digits.isEmpty() ? "" : "%" + digits + "%", text == null ? "" : text.toLowerCase(Locale.ROOT),
                typeFilter == null ? "" : typeFilter, statusFilter == null ? "" : statusFilter,
                pageRequest(page, size)), AdminVehicleServiceImpl::response);
    }

    @Override
    public AdminVehicleResponse findById(UUID id) {
        return response(vehicles.findById(id).orElseThrow(OfferMapper::notFound));
    }

    @Override
    @Transactional
    public AdminVehicleResponse restrict(UUID id, String reason) {
        User admin = users.getCurrentUser();
        Vehicle vehicle = vehicles.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (vehicle.isRestricted()) throw conflict("vehicle_restriction_active");
        String text = reason(reason);
        vehicle.setRestrictedAt(OffsetDateTime.now());
        vehicle.setRestrictedBy(admin);
        vehicle.setRestrictionReason(text);
        vehicles.saveAndFlush(vehicle);
        notifications.vehicleRestricted(vehicle.getOwner(), actions.record(admin, AdminActionType.VEHICLE_RESTRICTED,
                AdminTargetType.VEHICLE, null, vehicle.getId(), vehicle.getOwner().getId(), text, changes(vehicle)));
        return response(vehicle);
    }

    @Override
    @Transactional
    public AdminVehicleResponse lift(UUID id, String reason) {
        User admin = users.getCurrentUser();
        Vehicle vehicle = vehicles.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (!vehicle.isRestricted()) throw conflict("vehicle_restriction_not_active");
        String text = reason(reason);
        Map<String, Object> changes = changes(vehicle);
        changes.put("restrictedSince", toBishkek(vehicle.getRestrictedAt()));
        vehicle.setRestrictedAt(null);
        vehicle.setRestrictedBy(null);
        vehicle.setRestrictionReason(null);
        vehicles.saveAndFlush(vehicle);
        notifications.vehicleRestrictionLifted(vehicle.getOwner(), actions.record(admin,
                AdminActionType.VEHICLE_RESTRICTION_LIFTED, AdminTargetType.VEHICLE, null, vehicle.getId(),
                vehicle.getOwner().getId(), text, changes));
        return response(vehicle);
    }

    private static String reason(String reason) {
        String text = trimToNull(reason);
        if (text == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("reason", "required"));
        }
        return text;
    }

    private static Map<String, Object> changes(Vehicle vehicle) {
        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("licensePlate", vehicle.getLicensePlate());
        changes.put("vehicle", vehicle.getBrand() + " " + vehicle.getModel());
        return changes;
    }

    private static AdminVehicleResponse response(Vehicle vehicle) {
        User owner = vehicle.getOwner();
        return new AdminVehicleResponse(vehicle.getId(), vehicle.getType(), vehicle.getBrand(), vehicle.getModel(),
                vehicle.getLicensePlate(), vehicle.getColor(), vehicle.getPassengerCapacity(),
                vehicle.getLoadCapacityKg(), vehicle.getBodyType(), vehicle.isSupportsAnimalTransport(),
                new AdminVehicleResponse.Owner(owner.getId(), owner.getName(), owner.getEmail(), owner.getPhone()),
                vehicle.isRestricted(), toBishkek(vehicle.getRestrictedAt()), vehicle.getRestrictionReason(),
                vehicle.getRestrictedBy() == null ? null : toSummary(vehicle.getRestrictedBy()),
                toBishkek(vehicle.getCreatedAt()), toBishkek(vehicle.getUpdatedAt()));
    }

    private static String escape(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
