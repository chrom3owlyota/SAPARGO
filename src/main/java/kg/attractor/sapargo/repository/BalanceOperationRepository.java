package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.BalanceOperation;
import kg.attractor.sapargo.models.enums.BalanceOperationType;
import kg.attractor.sapargo.models.enums.OrderType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BalanceOperationRepository extends JpaRepository<BalanceOperation, UUID> {
    Page<BalanceOperation> findByDriverId(UUID driverId, Pageable pageable);
    Optional<BalanceOperation> findByIdAndDriverId(UUID id, UUID driverId);
    boolean existsByTypeAndOrderTypeAndOrderId(BalanceOperationType type, OrderType orderType, UUID orderId);
}
