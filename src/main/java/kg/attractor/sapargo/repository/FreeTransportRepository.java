package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.FreeTransport;
import kg.attractor.sapargo.models.enums.FreeTransportStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface FreeTransportRepository extends JpaRepository<FreeTransport, UUID>,
        JpaSpecificationExecutor<FreeTransport> {
    boolean existsByVehicle_IdAndStatusAndAvailableUntilAfter(UUID vehicleId,
            FreeTransportStatus status, OffsetDateTime now);

    @Override
    @EntityGraph(attributePaths = {"driver", "vehicle"})
    Page<FreeTransport> findAll(Specification<FreeTransport> specification, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"driver", "vehicle"})
    Optional<FreeTransport> findById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FreeTransport f where f.id = :id")
    Optional<FreeTransport> findByIdForUpdate(@Param("id") UUID id);
}
