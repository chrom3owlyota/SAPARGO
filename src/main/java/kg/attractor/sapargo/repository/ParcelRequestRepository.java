package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.ParcelRequest;
import kg.attractor.sapargo.models.enums.ParcelRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;


public interface ParcelRequestRepository extends JpaRepository<ParcelRequest, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ParcelRequest p join fetch p.trip t join fetch t.driver where p.id = :id")
    Optional<ParcelRequest> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"trip", "trip.driver", "sender"})
    List<ParcelRequest> findAllByOrderByIdDesc();

    @Query("select p.trip.id from ParcelRequest p where p.id = :id")
    Optional<UUID> findTripIdById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"trip", "trip.driver", "sender"})
    Page<ParcelRequest> findByTrip_Id(UUID tripId, Pageable pageable);

    @EntityGraph(attributePaths = {"trip", "trip.driver", "sender"})
    Page<ParcelRequest> findBySender_Id(UUID senderId, Pageable pageable);

    @EntityGraph(attributePaths = {"trip", "trip.driver", "sender"})
    Page<ParcelRequest> findBySender_IdAndStatusIn(UUID senderId,
                                                   java.util.Collection<ParcelRequestStatus> statuses, Pageable pageable);
    List<ParcelRequest> findByTrip_IdAndStatusIn(UUID tripId,
                                                 java.util.Collection<ParcelRequestStatus> statuses);
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
          update ParcelRequest p set p.status = :closed, p.updatedAt = :now
          where p.status in :waiting and p.trip.id in (select t.id from Trip t where t.departureAt <= :now)
          """)
    int closeExpired(@Param("now") OffsetDateTime now,
                     @Param("waiting") java.util.Collection<ParcelRequestStatus> waiting,
                     @Param("closed") ParcelRequestStatus closed);
    @Query("""
        select p from ParcelRequest p where p.status in :waiting
        and (p.trip.departureAt <= :now or p.trip.status <> :open or p.trip.removedAt is not null)
        """)
    List<ParcelRequest> findPendingToClose(
            @Param("waiting") java.util.Collection<ParcelRequestStatus> waiting,
            @Param("open") kg.attractor.sapargo.models.enums.TripStatus open,
            @Param("now") OffsetDateTime now, org.springframework.data.domain.Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("update ParcelRequest e set e.status = :closed, e.updatedAt = :now "
            + "where e.id = :id and e.status in :pending")
    int closeIfPending(@Param("id") UUID id, @Param("pending") Collection<ParcelRequestStatus> pending,
            @Param("closed") ParcelRequestStatus closed,
            @Param("now") OffsetDateTime now);
}
