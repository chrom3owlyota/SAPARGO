package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CommissionSetting;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.models.enums.CatalogKind;
import kg.attractor.sapargo.repository.CatalogItemRepository;
import kg.attractor.sapargo.repository.CommissionSettingRepository;
import kg.attractor.sapargo.service.CommissionService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class CommissionServiceImpl implements CommissionService {
    private final CommissionSettingRepository repository;
    private final UserService users;
    private final CatalogItemRepository catalog;

    public CommissionServiceImpl(CommissionSettingRepository repository, UserService users,
                                 CatalogItemRepository catalog) {
        this.repository = repository;
        this.users = users;
        this.catalog = catalog;
    }

    @Override
    public List<CommissionSettingResponse> listSettings() {
        return repository.findAllByOrderByScopeAsc().stream().map(CommissionServiceImpl::response).toList();
    }

    @Override
    @Transactional
    public CommissionSettingResponse upsert(CommissionSettingRequest request) {
        User actor = users.getCurrentUser();
        if (actor.getRoles().stream().noneMatch(role -> role.getRoleName() == RoleName.ADMIN)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden");
        }
        validate(request);
        if (request.vehicleType() != null && !catalog.existsByKindAndCode(CatalogKind.VEHICLE_TYPE, request.vehicleType())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("vehicleType", "invalid"));
        }
        if (request.serviceCategory() != null
                && !catalog.existsByKindAndCode(CatalogKind.SERVICE_CATEGORY, request.serviceCategory())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("serviceCategory", "invalid"));
        }
        CommissionSetting setting = find(request).orElseGet(CommissionSetting::new);
        setting.setScope(request.scope());
        setting.setServiceType(request.serviceType());
        setting.setServiceCategory(request.serviceCategory());
        setting.setVehicleType(request.vehicleType());
        setting.setEnabled(request.enabled());
        setting.setPercent(request.enabled() ? request.percent().setScale(2) : null);
        setting.setUpdatedBy(actor);
        setting.setUpdatedAt(OffsetDateTime.now(ZoneOffset.UTC));
        return response(repository.saveAndFlush(setting));
    }

    @Override
    public CommissionCalculationResponse calculate(OrderType serviceType, String vehicleType, BigDecimal amount) {
        return calculate(serviceType, vehicleType, null, amount);
    }

    @Override
    public CommissionCalculationResponse calculate(OrderType serviceType, String vehicleType, String serviceCategory,
                                                   BigDecimal amount) {
        if (serviceType == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("serviceType", "required"));
        }
        if (amount == null || amount.signum() < 0 || amount.scale() > 2
                || amount.compareTo(new BigDecimal("99999999999999999.99")) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("amount", "invalid"));
        }
        Optional<CommissionSetting> setting = vehicleType == null ? Optional.empty()
                : repository.findByScopeAndVehicleType(CommissionScope.VEHICLE, vehicleType);
        if (setting.isEmpty() && serviceCategory != null) {
            setting = repository.findByScopeAndServiceCategory(CommissionScope.SERVICE, serviceCategory);
        }
        if (setting.isEmpty()) setting = repository.findByScopeAndServiceType(CommissionScope.SERVICE, serviceType);
        if (setting.isEmpty()) {
            setting = repository.findByScopeAndVehicleTypeIsNullAndServiceTypeIsNull(CommissionScope.GENERAL);
        }
        boolean enabled = setting.isPresent() && setting.get().isEnabled();
        BigDecimal percent = enabled ? setting.get().getPercent() : BigDecimal.ZERO;
        BigDecimal commission = amount.multiply(percent)
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        return new CommissionCalculationResponse(serviceType, vehicleType, amount, percent, commission,
                setting.map(CommissionSetting::getScope).orElse(null), enabled, serviceCategory);
    }

    @Override
    @Transactional
    public void delete(java.util.UUID id) {
        User actor = users.getCurrentUser();
        if (actor.getRoles().stream().noneMatch(role -> role.getRoleName() == RoleName.ADMIN)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden");
        }
        repository.findById(id).ifPresent(repository::delete);
    }

    private Optional<CommissionSetting> find(CommissionSettingRequest request) {
        CommissionScope scope = request.scope();
        return switch (scope) {
            case GENERAL -> repository.findByScopeAndVehicleTypeIsNullAndServiceTypeIsNull(scope);
            case SERVICE -> request.serviceCategory() != null
                    ? repository.findByScopeAndServiceCategory(scope, request.serviceCategory())
                    : repository.findByScopeAndServiceType(scope, request.serviceType());
            case VEHICLE -> repository.findByScopeAndVehicleType(scope, request.vehicleType());
        };
    }

    private static void validate(CommissionSettingRequest request) {
        if (request == null || request.scope() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("scope", "required"));
        }
        boolean valid = switch (request.scope()) {
            case GENERAL -> request.serviceType() == null && request.serviceCategory() == null
                    && request.vehicleType() == null;
            case SERVICE -> (request.serviceType() == null) != (request.serviceCategory() == null)
                    && request.vehicleType() == null;
            case VEHICLE -> request.serviceType() == null && request.serviceCategory() == null
                    && request.vehicleType() != null;
        };
        if (!valid) throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("scope", "invalid_combination"));
        if (request.enabled() && (request.percent() == null || request.percent().signum() < 0
                || request.percent().compareTo(new BigDecimal("100")) > 0
                || request.percent().scale() > 2)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("percent", "invalid"));
        }
        if (!request.enabled() && request.percent() != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("percent", "must_be_null_when_disabled"));
        }
    }

    private static CommissionSettingResponse response(CommissionSetting setting) {
        return new CommissionSettingResponse(setting.getId(), setting.getScope(), setting.getServiceType(),
                setting.getVehicleType(), setting.isEnabled(), setting.getPercent(),
                setting.getUpdatedBy().getId(), setting.getUpdatedAt(), setting.getServiceCategory());
    }
}
