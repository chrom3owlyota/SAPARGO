package kg.attractor.sapargo.repository;



import kg.attractor.sapargo.models.CargoRequest;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CargoRequestRepository extends JpaRepository<CargoRequest, UUID> {
    @EntityGraph(attributePaths = "client")
    List<CargoRequest> findAllByOrderByIdDesc();
}
