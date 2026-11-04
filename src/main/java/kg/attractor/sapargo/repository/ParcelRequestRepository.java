package kg.attractor.sapargo.repository;



import kg.attractor.sapargo.models.ParcelRequest;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
                                                   java.util.Collection<kg.attractor.sapargo.models.enums.ParcelRequestStatus> statuses, Pageable pageable);
    List<ParcelRequest> findByTrip_IdAndStatusIn(UUID tripId,
                                                 java.util.Collection<kg.attractor.sapargo.models.enums.ParcelRequestStatus> statuses);
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
          update ParcelRequest p set p.status = :closed, p.updatedAt = :now
          where p.status in :waiting and p.trip.id in (select t.id from Trip t where t.departureAt <= :now)
          """)
    int closeExpired(@Param("now") java.time.OffsetDateTime now,
                     @Param("waiting") java.util.Collection<kg.attractor.sapargo.models.enums.ParcelRequestStatus> waiting,
                     @Param("closed") kg.attractor.sapargo.models.enums.ParcelRequestStatus closed);
    @Query("""
        select p from ParcelRequest p where p.status in :waiting
        and (p.trip.departureAt <= :now or p.trip.status <> :open or p.trip.removedAt is not null)
        """)
    List<ParcelRequest> findPendingToClose(
            @Param("waiting") java.util.Collection<kg.attractor.sapargo.models.enums.ParcelRequestStatus> waiting,
            @Param("open") kg.attractor.sapargo.models.enums.TripStatus open,
            @Param("now") java.time.OffsetDateTime now, org.springframework.data.domain.Pageable pageable);

}
