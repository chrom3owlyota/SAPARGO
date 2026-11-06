package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.dto.TripSeatCount;
import kg.attractor.sapargo.models.PassengerRequest;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.*;


public interface PassengerRequestRepository extends JpaRepository<PassengerRequest, UUID> {
    @EntityGraph(attributePaths = {"trip", "trip.driver", "passenger"})
    List<PassengerRequest> findAllByOrderByIdDesc();
    boolean existsByTrip_IdAndPassenger_IdAndStatusIn(UUID tripId, UUID passengerId, List<PassengerRequestStatus> statuses);
    long countByTrip_IdAndStatus(UUID tripId, PassengerRequestStatus status);
    long countByTrip_IdAndStatusIn(UUID tripId, Collection<PassengerRequestStatus> statuses);
    @Query("""
        select new kg.attractor.sapargo.dto.TripSeatCount(p.trip.id, count(p))
        from PassengerRequest p where p.trip.id in :tripIds and p.status in :statuses
        group by p.trip.id
        """)
    List<TripSeatCount> countSeatsByTripIds(@Param("tripIds") Collection<UUID> tripIds,
            @Param("statuses") Collection<PassengerRequestStatus> statuses);
    @Query("select p.trip.id from PassengerRequest p where p.id = :id")
    Optional<UUID> findTripIdById(@Param("id") UUID id);
    @EntityGraph(attributePaths = {"trip", "trip.driver", "passenger"})
    Page<PassengerRequest> findByTrip_Id(UUID tripId, Pageable pageable);
    @EntityGraph(attributePaths = {"trip", "trip.driver", "passenger"})
    Page<PassengerRequest> findByPassenger_Id(UUID passengerId, Pageable pageable);
    @EntityGraph(attributePaths = {"trip", "trip.driver", "passenger"})
    Page<PassengerRequest> findByPassenger_IdAndStatusIn(UUID passengerId,
            Collection<PassengerRequestStatus> statuses, Pageable pageable);
    List<PassengerRequest> findByTrip_IdAndStatusIn(UUID tripId, Collection<PassengerRequestStatus> statuses);
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update PassengerRequest p set p.status = :closed, p.updatedAt = :now "
            + "where p.status = :pending and p.trip.id in "
            + "(select t.id from Trip t where t.departureAt <= :now)")
    int closeExpired(@Param("now") OffsetDateTime now, @Param("pending") PassengerRequestStatus pending,
                     @Param("closed") PassengerRequestStatus closed);
    @Query("""
        select p from PassengerRequest p where p.status = :pending
        and (p.trip.departureAt <= :now or p.trip.status <> :open or p.trip.removedAt is not null)
        """)
    List<PassengerRequest> findPendingToClose(@Param("pending") PassengerRequestStatus pending,
            @Param("open") kg.attractor.sapargo.models.enums.TripStatus open,
            @Param("now") OffsetDateTime now, Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("update PassengerRequest e set e.status = :closed, e.updatedAt = :now "
            + "where e.id = :id and e.status = :pending")
    int closeIfPending(@Param("id") UUID id, @Param("pending") PassengerRequestStatus pending,
            @Param("closed") PassengerRequestStatus closed,
            @Param("now") OffsetDateTime now);
}
