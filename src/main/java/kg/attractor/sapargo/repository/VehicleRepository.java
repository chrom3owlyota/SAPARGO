package kg.attractor.sapargo.repository;
import kg.attractor.sapargo.models.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {
    Optional<Vehicle> findByOwner_Id(UUID ownerId);
    boolean existsByOwner_Id(UUID ownerId);
    boolean existsByLicensePlateIgnoreCase(String licensePlate);



    boolean existsByOwner_Id(UUID ownerId);

}
