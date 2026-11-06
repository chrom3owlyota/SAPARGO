package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.DriverBalance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface DriverBalanceRepository extends JpaRepository<DriverBalance, UUID> {
    @Modifying
    @Query(value = "insert into driver_balances(driver_id, amount) values (:id, 0) on conflict do nothing", nativeQuery = true)
    void createIfMissing(@Param("id") UUID id);
}
