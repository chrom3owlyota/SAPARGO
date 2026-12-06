package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.CommissionSetting;
import kg.attractor.sapargo.models.enums.CommissionScope;
import kg.attractor.sapargo.models.enums.OrderType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommissionSettingRepository extends JpaRepository<CommissionSetting, UUID> {
    Optional<CommissionSetting> findByScopeAndVehicleType(CommissionScope scope, String vehicleType);
    Optional<CommissionSetting> findByScopeAndServiceType(CommissionScope scope, OrderType serviceType);
    Optional<CommissionSetting> findByScopeAndServiceCategory(CommissionScope scope, String serviceCategory);
    Optional<CommissionSetting> findByScopeAndVehicleTypeIsNullAndServiceTypeIsNull(CommissionScope scope);
    List<CommissionSetting> findAllByOrderByScopeAsc();
}
