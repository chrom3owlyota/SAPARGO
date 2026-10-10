package kg.attractor.sapargo.repository;
import org.springframework.data.domain.Pageable;

import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.enums.TripStatus;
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

public interface TripRepository extends JpaRepository<Trip, UUID>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Trip> {

    @EntityGraph(attributePaths = {"driver", "vehicle"})
    List<Trip> findAllByOrderByDepartureAtAsc();

    @EntityGraph(attributePaths = {"driver", "vehicle"})
    @Query("""
        SELECT t FROM Trip t
        WHERE t.status = :status
          AND t.departureAt >= :fromDate
          AND t.departureAt < :toDate
          AND LOWER(t.from.localityKey) = LOWER(:fromLocalityKey)
          AND LOWER(t.to.localityKey) = LOWER(:toLocalityKey)
        ORDER BY t.departureAt ASC
        """)
    List<Trip> searchByRouteAndDate(
            @Param("status") TripStatus status,
            @Param("fromDate") OffsetDateTime fromDate,
            @Param("toDate") OffsetDateTime toDate,
            @Param("fromLocalityKey") String fromLocalityKey,
            @Param("toLocalityKey") String toLocalityKey
    );

    @EntityGraph(attributePaths = {"driver", "vehicle"})
    List<Trip> findAllByDriver_IdOrderByDepartureAtAsc(UUID driverId);




    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Trip t where t.id = :id")
    Optional<Trip> findByIdForUpdate(@Param("id") UUID id);
    org.springframework.data.domain.Page<Trip> findByDriver_Id(UUID ownerId, Pageable pageable);
}
