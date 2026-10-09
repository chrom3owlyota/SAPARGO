package kg.attractor.sapargo.repository;



import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.CargoRequest;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CargoRequestRepository extends JpaRepository<CargoRequest, UUID> {
    @EntityGraph(attributePaths = "client")
    List<CargoRequest> findAllByOrderByIdDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CargoRequest c where c.id = :id")
    Optional<CargoRequest> findByIdForUpdate(@Param("id") UUID id);
}