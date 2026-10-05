package kg.attractor.sapargo.repository;
import kg.attractor.sapargo.models.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {
    Optional<Vehicle> findByOwner_Id(Long ownerId);
    boolean existsByLicensePlateIgnoreCase(String licensePlate);
}
