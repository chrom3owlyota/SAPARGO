package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AdminBalanceDriverResponse;
import kg.attractor.sapargo.dto.AdminBalanceOperationDetails;
import kg.attractor.sapargo.dto.AdminBalanceOperationResponse;
import kg.attractor.sapargo.dto.AdminBalanceOperationResult;
import kg.attractor.sapargo.dto.AdminDriverBalancePage;
import kg.attractor.sapargo.dto.AdminDriverBalanceResponse;
import kg.attractor.sapargo.dto.AdminDriverBalanceRow;
import kg.attractor.sapargo.dto.AdminRestrictionResponse;
import kg.attractor.sapargo.dto.BalanceAdjustmentRequest;
import kg.attractor.sapargo.dto.BalanceTopUpRequest;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.BalanceOperation;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import kg.attractor.sapargo.models.enums.BalanceOperationType;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.AdminBalanceQueryRepository;
import kg.attractor.sapargo.repository.BalanceOperationRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.service.AdminActionService;
import kg.attractor.sapargo.service.AdminBalanceService;
import kg.attractor.sapargo.service.AdminRestrictionService;
import kg.attractor.sapargo.service.DriverBalanceService;
import kg.attractor.sapargo.service.RestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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
import static kg.attractor.sapargo.service.impl.OfferMapper.toSummary;
import static kg.attractor.sapargo.service.impl.OfferMapper.trimToNull;

@Service
@Transactional(readOnly = true)
public class AdminBalanceServiceImpl implements AdminBalanceService {
    private static final Set<String> SIGNS = Set.of("POSITIVE", "ZERO", "NEGATIVE");

    private final AdminBalanceQueryRepository balances;
    private final BalanceOperationRepository operations;
    private final DriverBalanceService driverBalances;
    private final RestrictionService restrictions;
    private final AdminRestrictionService adminRestrictions;
    private final AdminActionService actions;
    private final UserRepository userRepository;
    private final UserService users;
    private final JdbcTemplate jdbc;

    public AdminBalanceServiceImpl(AdminBalanceQueryRepository balances, BalanceOperationRepository operations,
                                   DriverBalanceService driverBalances, RestrictionService restrictions,
                                   AdminRestrictionService adminRestrictions, AdminActionService actions,
                                   UserRepository userRepository, UserService users, JdbcTemplate jdbc) {
        this.balances = balances;
        this.operations = operations;
        this.driverBalances = driverBalances;
        this.restrictions = restrictions;
        this.adminRestrictions = adminRestrictions;
        this.actions = actions;
        this.userRepository = userRepository;
        this.users = users;
        this.jdbc = jdbc;
    }

    @Override
    public AdminDriverBalancePage search(String query, String sign, String sort, int page, int size) {
        pageRequest(page, size);
        String text = trimToNull(query);
        String signFilter = trimToNull(sign);
        String order = trimToNull(sort);
        if (text != null && text.length() > AdminUserServiceImpl.MAX_QUERY_LENGTH
                || signFilter != null && !SIGNS.contains(signFilter)
                || order != null && !order.equals("amount,asc") && !order.equals("amount,desc")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        AdminBalanceQueryRepository.Filter filter;
        if (text == null) {
            filter = new AdminBalanceQueryRepository.Filter(null, null, "", signFilter);
        } else {
            String digits = text.matches("[+()\\s0-9-]+") ? text.replaceAll("[^0-9]", "") : "";
            filter = new AdminBalanceQueryRepository.Filter("%" + escape(text.toLowerCase(Locale.ROOT)) + "%",
                    uuid(text), digits.isEmpty() ? "" : "%" + digits + "%", signFilter);
        }
        List<AdminDriverBalanceRow> items = balances.find(filter, "amount,desc".equals(order), size, (long) page * size)
                .stream()
                .map(row -> new AdminDriverBalanceRow(
                        new AdminBalanceDriverResponse(row.id(), row.name(), row.email(), row.phone()),
                        OfferMapper.money(row.amount()), row.amount().signum() < 0, toBishkek(row.lastChangedAt())))
                .toList();
        return new AdminDriverBalancePage(items, page, size, balances.count(filter), balances.negativeCount());
    }

    @Override
    public AdminDriverBalanceResponse findByDriver(UUID driverId) {
        return balance(driver(driverId));
    }

    @Override
    public PageResponse<AdminBalanceOperationResponse> operations(UUID driverId, BalanceOperationType type,
                                                                  LocalDate from, LocalDate to, int page, int size) {
        pageRequest(page, size);
        if (from != null && to != null && from.isAfter(to)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        driver(driverId);
        Specification<BalanceOperation> filter = (root, query, cb) -> cb.equal(root.get("driverId"), driverId);
        if (type != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("type"), type));
        if (from != null) {
            OffsetDateTime start = from.atStartOfDay(BISHKEK).toOffsetDateTime();
            filter = filter.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), start));
        }
        if (to != null) {
            OffsetDateTime end = to.plusDays(1).atStartOfDay(BISHKEK).toOffsetDateTime();
            filter = filter.and((root, query, cb) -> cb.lessThan(root.get("createdAt"), end));
        }
        var result = operations.findAll(filter, PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new PageResponse<>(result.getContent().stream().map(AdminBalanceServiceImpl::response).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    public AdminBalanceOperationDetails operation(UUID driverId, UUID operationId) {
        driver(driverId);
        BalanceOperation operation = operations.findByIdAndDriverId(operationId, driverId)
                .orElseThrow(OfferMapper::notFound);
        return new AdminBalanceOperationDetails(response(operation),
                actions.forTarget(AdminTargetType.BALANCE_OPERATION, operation.getType().name(), operation.getId()));
    }

    @Override
    @Transactional
    public AdminBalanceOperationResult topUp(UUID driverId, BalanceTopUpRequest request) {
        return apply(driverId, BalanceOperationType.TOP_UP, request.amount(), request.reason(), request.requestId(),
                null, AdminActionType.BALANCE_TOPPED_UP);
    }

    @Override
    @Transactional
    public AdminBalanceOperationResult adjust(UUID driverId, BalanceAdjustmentRequest request) {
        if (request.amount().signum() == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("amount", "invalid"));
        }
        return apply(driverId, BalanceOperationType.ADJUSTMENT, request.amount(), request.reason(),
                request.requestId(), request.correctsOperationId(), AdminActionType.BALANCE_ADJUSTED);
    }

    private AdminBalanceOperationResult apply(UUID driverId, BalanceOperationType type, BigDecimal amount,
                                              String reason, UUID requestId, UUID correctsOperationId,
                                              AdminActionType action) {
        User admin = users.getCurrentUser();
        User driver = driver(driverId);
        var result = driverBalances.adminOperation(driver, admin, type, OfferMapper.money(amount), reason.trim(),
                requestId, correctsOperationId);
        BalanceOperation operation = result.operation();
        if (result.created()) {
            Map<String, Object> changes = new LinkedHashMap<>();
            changes.put("amount", operation.getAmount());
            changes.put("balance", Map.of("from", operation.getBalanceAfter().subtract(operation.getAmount()),
                    "to", operation.getBalanceAfter()));
            if (correctsOperationId != null) changes.put("correctsOperationId", correctsOperationId);
            actions.record(admin, action, AdminTargetType.BALANCE_OPERATION, type.name(), operation.getId(),
                    driver.getId(), operation.getReason(), changes);
        }
        return new AdminBalanceOperationResult(response(operation), balance(driver), !result.created());
    }

    private AdminDriverBalanceResponse balance(User driver) {
        BigDecimal amount = jdbc.queryForObject(
                "select coalesce((select amount from driver_balances where driver_id = ?), 0)",
                BigDecimal.class, driver.getId());
        OffsetDateTime now = OffsetDateTime.now();
        List<AdminRestrictionResponse> active = restrictions.active(driver.getId()).stream()
                .map(restriction -> adminRestrictions.toResponse(restriction, now)).toList();
        boolean negative = amount.signum() < 0;
        return new AdminDriverBalanceResponse(
                new AdminBalanceDriverResponse(driver.getId(), driver.getName(), driver.getEmail(), driver.getPhone()),
                OfferMapper.money(amount), "KGS", negative, !negative && active.isEmpty(),
                operations.lastChangedAt(driver.getId()).map(OfferMapper::toBishkek).orElse(null),
                operations.countByDriverId(driver.getId()), active);
    }

    private User driver(UUID driverId) {
        User driver = userRepository.findById(driverId).orElseThrow(OfferMapper::notFound);
        if (driver.getRoles().stream().noneMatch(role -> role.getRoleName() == RoleName.DRIVER)) {
            throw OfferMapper.notFound();
        }
        return driver;
    }

    private static AdminBalanceOperationResponse response(BalanceOperation operation) {
        return new AdminBalanceOperationResponse(operation.getId(), operation.getDriverId(), operation.getType(),
                operation.getAmount(), operation.getBalanceAfter().subtract(operation.getAmount()),
                operation.getBalanceAfter(), operation.getReason(), operation.getOrderType(), operation.getOrderId(),
                operation.getOrderLink(), operation.getOrderAmount(), operation.getCommissionPercent(),
                operation.getCommissionEnabled(), operation.getCommissionScope(),
                operation.getCreatedBy() == null ? null : toSummary(operation.getCreatedBy()),
                operation.getCorrectsOperationId(), toBishkek(operation.getCreatedAt()), operation.getRequestId(),
                operation.getPromotionId(), operation.getServiceKind(), operation.getListingType(), operation.getListingId());
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static String escape(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
