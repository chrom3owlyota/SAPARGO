package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import kg.attractor.sapargo.models.enums.TripStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TripRepository extends JpaRepository<Trip, UUID> {

    @EntityGraph(attributePaths = {"driver", "vehicle"})
    List<Trip> findAllByOrderByDepartureAtAsc();

    @EntityGraph(attributePaths = {"driver", "vehicle"})
    @Query("""
        select t from Trip t
        where t.status = :status and t.departureAt > :now
          and t.from.localityKey = coalesce(:fromKey, t.from.localityKey)
          and t.to.localityKey = coalesce(:toKey, t.to.localityKey)
          and (:filterDate = false or (t.departureAt >= :dateFrom and t.departureAt < :dateTo))
          and ((:parcelsOnly = true and t.allowsParcels = true)
            or (:parcelsOnly = false and t.offeredSeats >
                (select count(p) from PassengerRequest p where p.trip = t and p.status = :confirmed)))
        """)
    Page<Trip> search(@Param("status") TripStatus status, @Param("now") OffsetDateTime now,
            @Param("fromKey") String fromKey, @Param("toKey") String toKey,
            @Param("filterDate") boolean filterDate, @Param("dateFrom") OffsetDateTime dateFrom,
            @Param("dateTo") OffsetDateTime dateTo, @Param("parcelsOnly") boolean parcelsOnly,
            @Param("confirmed") PassengerRequestStatus confirmed, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Trip t where t.id = :id")
    Optional<Trip> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"driver", "vehicle"})
    Page<Trip> findByDriver_Id(UUID ownerId, Pageable pageable);

    @EntityGraph(attributePaths = {"driver", "vehicle"})
    Page<Trip> findByDriver_IdAndStatusIn(UUID driverId, Collection<TripStatus> statuses, Pageable pageable);

    long countByDriver_IdAndStatus(UUID driverId, TripStatus status);

    boolean existsByVehicle_IdAndStatusAndDepartureAtAfter(UUID vehicleId, TripStatus status, OffsetDateTime now);
}
