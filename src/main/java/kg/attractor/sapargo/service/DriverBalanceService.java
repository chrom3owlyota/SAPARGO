package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.BalanceOperationRepository;
import kg.attractor.sapargo.repository.DriverBalanceRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.*;

@Service
@Transactional(readOnly = true)
public class DriverBalanceService {
    private final DriverBalanceRepository balances;
    private final BalanceOperationRepository operations;
    private final CommissionService commissions;
    private final JdbcTemplate jdbc;

    public DriverBalanceService(DriverBalanceRepository balances, BalanceOperationRepository operations,
                                CommissionService commissions, JdbcTemplate jdbc) {
        this.balances = balances;
        this.operations = operations;
        this.commissions = commissions;
        this.jdbc = jdbc;
    }

    @Transactional
    public DriverBalanceResponse current(User driver) {
        requireDriver(driver);
        balances.createIfMissing(driver.getId());
        BigDecimal amount = jdbc.queryForObject("select amount from driver_balances where driver_id = ?",
                BigDecimal.class, driver.getId());
        return new DriverBalanceResponse(amount, "KGS", amount.signum() < 0);
    }

    public PageResponse<BalanceOperationResponse> history(User driver, int page, int size) {
        return history(driver, "ALL", page, size);
    }

    public PageResponse<BalanceOperationResponse> history(User driver, String direction, int page, int size) {
        requireDriver(driver);
        if (page < 0 || size < 1 || size > 100) throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        PageRequest pageable = PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        Page<BalanceOperation> result;
        if ("IN".equals(direction)) {
            result = operations.findByDriverIdAndAmountGreaterThan(driver.getId(), BigDecimal.ZERO, pageable);
        } else if ("OUT".equals(direction)) {
            result = operations.findByDriverIdAndAmountLessThan(driver.getId(), BigDecimal.ZERO, pageable);
        } else if ("ALL".equals(direction)) {
            result = operations.findByDriverId(driver.getId(), pageable);
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("direction", "invalid"));
        }
        return new PageResponse<>(result.getContent().stream().map(this::response).toList(),
                page, size, result.getTotalElements());
    }

    public BalanceOperationResponse operation(User driver, UUID id) {
        requireDriver(driver);
        return response(operations.findByIdAndDriverId(id, driver.getId()).orElseThrow(
                kg.attractor.sapargo.service.impl.OfferMapper::notFound));
    }

    // The existing checkout simulates card payments; no bank card data reaches this service.
    @Transactional
    public BalanceOperationResponse topUp(User driver, DriverBalanceTopUpRequest request) {
        requireDriver(driver);
        BigDecimal before = lock(driver.getId());
        Optional<BalanceOperation> existing = operations.findByRequestId(request.requestId());
        if (existing.isPresent()) {
            BalanceOperation found = existing.get();
            if (!found.getDriverId().equals(driver.getId()) || found.getType() != BalanceOperationType.TOP_UP
                    || !"DEMO_CARD_TOP_UP".equals(found.getReason())
                    || found.getCreatedBy() == null || !found.getCreatedBy().getId().equals(driver.getId())
                    || found.getAmount().compareTo(request.amount()) != 0) {
                throw new ApiException(HttpStatus.CONFLICT, "request_id_reused");
            }
            return response(found);
        }
        BigDecimal after = before.add(request.amount());
        jdbc.update("update driver_balances set amount = ? where driver_id = ?", after, driver.getId());
        BalanceOperation operation = new BalanceOperation();
        operation.setDriverId(driver.getId());
        operation.setType(BalanceOperationType.TOP_UP);
        operation.setAmount(request.amount());
        operation.setBalanceAfter(after);
        operation.setReason("DEMO_CARD_TOP_UP");
        operation.setCreatedBy(driver);
        operation.setRequestId(request.requestId());
        try {
            return response(operations.saveAndFlush(operation));
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "request_id_reused");
        }
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void requireAvailable(User driver) {
        requireDriver(driver);
        if (lock(driver.getId()).signum() < 0) throw new ApiException(HttpStatus.CONFLICT, "driver_balance_negative");
    }

    @Transactional
    public void charge(User driver, OrderType type, UUID orderId, String vehicleType,
                       BigDecimal orderAmount, String orderLink) {
        charge(driver, type, orderId, vehicleType, null, orderAmount, orderLink);
    }

    @Transactional
    public void charge(User driver, OrderType type, UUID orderId, String vehicleType, String serviceCategory,
                       BigDecimal orderAmount, String orderLink) {
        requireDriver(driver);
        BigDecimal before = lock(driver.getId());
        if (operations.existsByTypeAndOrderTypeAndOrderId(BalanceOperationType.COMMISSION, type, orderId)) return;
        if (orderAmount == null) throw new ApiException(HttpStatus.CONFLICT, "order_total_required");
        CommissionCalculationResponse calculation = commissions.calculate(type, vehicleType, serviceCategory, orderAmount);
        BigDecimal debit = calculation.commission().negate();
        BigDecimal after = before.add(debit);
        jdbc.update("update driver_balances set amount = ? where driver_id = ?", after, driver.getId());
        BalanceOperation operation = new BalanceOperation();
        operation.setDriverId(driver.getId());
        operation.setType(BalanceOperationType.COMMISSION);
        operation.setAmount(debit);
        operation.setBalanceAfter(after);
        operation.setReason("ORDER_COMPLETED");
        operation.setOrderType(type);
        operation.setOrderId(orderId);
        operation.setOrderLink(orderLink);
        operation.setOrderAmount(orderAmount);
        operation.setCommissionPercent(calculation.percent());
        operation.setCommissionEnabled(calculation.enabled());
        operation.setCommissionScope(calculation.appliedScope());
        operations.saveAndFlush(operation);
    }

    // Called within the promotion transaction; the row lock is held through debit and activation.
    @Transactional
    public boolean canPayPromotion(User driver, BigDecimal price) {
        requireDriver(driver);
        return lock(driver.getId()).compareTo(price) >= 0;
    }

    @Transactional
    public BalanceOperation payPromotion(User driver, PromotionResponse promotion, UUID requestId) {
        requireDriver(driver);
        BigDecimal before = lock(driver.getId());
        if (before.compareTo(promotion.price()) < 0) throw new ApiException(HttpStatus.CONFLICT, "promotion_insufficient_balance");
        BigDecimal after = before.subtract(promotion.price());
        jdbc.update("update driver_balances set amount = ? where driver_id = ?", after, driver.getId());
        BalanceOperation operation = new BalanceOperation();
        operation.setDriverId(driver.getId()); operation.setType(BalanceOperationType.SERVICE_PAYMENT);
        operation.setAmount(promotion.price().negate()); operation.setBalanceAfter(after);
        operation.setReason("PROMOTION_PAYMENT"); operation.setRequestId(requestId);
        operation.setPromotionId(promotion.id()); operation.setServiceKind(promotion.kind());
        operation.setListingType(promotion.listingType()); operation.setListingId(promotion.listingId());
        try { return operations.saveAndFlush(operation); }
        catch (DataIntegrityViolationException exception) { throw new ApiException(HttpStatus.CONFLICT, "request_id_reused"); }
    }

    @Transactional
    public AdminOperationResult adminOperation(User driver, User admin, BalanceOperationType type, BigDecimal amount,
                                               String reason, UUID requestId, UUID correctsOperationId) {
        requireDriver(driver);
        BigDecimal before = lock(driver.getId());
        Optional<BalanceOperation> existing = operations.findByRequestId(requestId);
        if (existing.isPresent()) {
            BalanceOperation found = existing.get();
            if (!found.getDriverId().equals(driver.getId()) || found.getType() != type
                    || found.getAmount().compareTo(amount) != 0
                    || !Objects.equals(trim(found.getReason()), trim(reason))
                    || !Objects.equals(found.getCorrectsOperationId(), correctsOperationId)) {
                throw new ApiException(HttpStatus.CONFLICT, "request_id_reused");
            }
            return new AdminOperationResult(found, false);
        }
        if (correctsOperationId != null && operations.findByIdAndDriverId(correctsOperationId, driver.getId()).isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("correctsOperationId", "invalid"));
        }
        BigDecimal after = before.add(amount);
        jdbc.update("update driver_balances set amount = ? where driver_id = ?", after, driver.getId());
        BalanceOperation operation = new BalanceOperation();
        operation.setDriverId(driver.getId());
        operation.setType(type);
        operation.setAmount(amount);
        operation.setBalanceAfter(after);
        operation.setReason(reason);
        operation.setCreatedBy(admin);
        operation.setRequestId(requestId);
        operation.setCorrectsOperationId(correctsOperationId);
        try {
            operations.saveAndFlush(operation);
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "request_id_reused");
        }
        return new AdminOperationResult(operation, true);
    }

    public record AdminOperationResult(BalanceOperation operation, boolean created) {
    }

    public String vehicleType(VehicleSnapshot snapshot, Vehicle vehicle) {
        return snapshot != null && snapshot.getType() != null ? snapshot.getType()
                : vehicle == null ? null : vehicle.getType();
    }

    private BigDecimal lock(UUID driverId) {
        balances.createIfMissing(driverId);
        return jdbc.queryForObject("select amount from driver_balances where driver_id = ? for update",
                BigDecimal.class, driverId);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private void requireDriver(User user) {
        if (user.getRoles().stream().noneMatch(role -> role.getRoleName() == RoleName.DRIVER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden");
        }
    }

    private BalanceOperationResponse response(BalanceOperation operation) {
        return new BalanceOperationResponse(operation.getId(), operation.getType(), operation.getAmount(),
                operation.getBalanceAfter(), operation.getReason(), operation.getOrderType(), operation.getOrderId(),
                operation.getOrderLink(), operation.getOrderAmount(), operation.getCommissionPercent(),
                operation.getCommissionEnabled(), operation.getCommissionScope(), toBishkek(operation.getCreatedAt()), operation.getRequestId(), operation.getPromotionId(),
                operation.getServiceKind(), operation.getListingType(), operation.getListingId());
    }
}
