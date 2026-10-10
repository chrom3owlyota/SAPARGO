package kg.attractor.sapargo.repository;



import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.VehicleType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface CargoRequestRepository extends JpaRepository<CargoRequest, UUID>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<CargoRequest> {

    @EntityGraph(attributePaths = "client")
    List<CargoRequest> findAllByOrderByIdDesc();

    @EntityGraph(attributePaths = "client")
    @Query("""
        SELECT c
        FROM CargoRequest c
        WHERE c.status = :status
          AND c.departureAt >= :fromDate
          AND c.departureAt < :toDate
          AND LOWER(c.from.localityKey) = LOWER(:fromLocalityKey)
          AND LOWER(c.to.localityKey) = LOWER(:toLocalityKey)
          AND c.vehicleType = :vehicleType
        ORDER BY c.departureAt ASC
        """)
    List<CargoRequest> searchByRouteDateAndVehicleType(
            @Param("status") CargoRequestStatus status,
            @Param("fromDate") OffsetDateTime fromDate,
            @Param("toDate") OffsetDateTime toDate,
            @Param("fromLocalityKey") String fromLocalityKey,
            @Param("toLocalityKey") String toLocalityKey,
            @Param("vehicleType") VehicleType vehicleType,
            Pageable pageable
    );

    @EntityGraph(attributePaths = "client")
    List<CargoRequest> findAllByClient_IdOrderByDepartureAtAsc(UUID clientId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from CargoRequest t where t.id = :id")
    Optional<CargoRequest> findByIdForUpdate(@Param("id") UUID id);
    org.springframework.data.domain.Page<CargoRequest> findByClient_Id(UUID ownerId, Pageable pageable);
}
