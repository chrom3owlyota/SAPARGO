package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.BalanceOperation;
import kg.attractor.sapargo.models.enums.BalanceOperationType;
import kg.attractor.sapargo.models.enums.OrderType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface BalanceOperationRepository extends JpaRepository<BalanceOperation, UUID>,
        JpaSpecificationExecutor<BalanceOperation> {
    Page<BalanceOperation> findByDriverId(UUID driverId, Pageable pageable);
    Page<BalanceOperation> findByDriverIdAndAmountGreaterThan(UUID driverId, BigDecimal amount, Pageable pageable);
    Page<BalanceOperation> findByDriverIdAndAmountLessThan(UUID driverId, BigDecimal amount, Pageable pageable);
    Optional<BalanceOperation> findByIdAndDriverId(UUID id, UUID driverId);
    boolean existsByTypeAndOrderTypeAndOrderId(BalanceOperationType type, OrderType orderType, UUID orderId);

    @Override
    @EntityGraph(attributePaths = "createdBy")
    Page<BalanceOperation> findAll(Specification<BalanceOperation> specification, Pageable pageable);

    @EntityGraph(attributePaths = "createdBy")
    Optional<BalanceOperation> findByRequestId(UUID requestId);

    long countByDriverId(UUID driverId);

    Optional<BalanceOperation> findFirstByDriverIdOrderByCreatedAtDescIdDesc(UUID driverId);

    default Optional<OffsetDateTime> lastChangedAt(UUID driverId) {
        return findFirstByDriverIdOrderByCreatedAtDescIdDesc(driverId).map(BalanceOperation::getCreatedAt);
    }
}
