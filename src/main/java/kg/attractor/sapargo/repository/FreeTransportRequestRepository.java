package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.FreeTransportRequest;
import kg.attractor.sapargo.models.enums.FreeTransportRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;


public interface FreeTransportRequestRepository extends JpaRepository<FreeTransportRequest, UUID>,
        JpaSpecificationExecutor<FreeTransportRequest> {
    boolean existsByFreeTransport_Vehicle_IdAndStatus(UUID vehicleId, FreeTransportRequestStatus status);

    @Override
    @EntityGraph(attributePaths = {"freeTransport", "freeTransport.driver", "client"})
    Page<FreeTransportRequest> findAll(Specification<FreeTransportRequest> specification, Pageable pageable);

    @Query("select r.freeTransport.id from FreeTransportRequest r where r.id = :id")
    Optional<UUID> findFreeTransportIdById(@Param("id") UUID id);

    List<FreeTransportRequest> findByFreeTransport_IdAndClient_IdAndStatusIn(
            UUID transportId, UUID clientId, Collection<FreeTransportRequestStatus> statuses);

    boolean existsByFreeTransport_IdAndClient_IdAndStatusIn(UUID transportId, UUID clientId,
                                                            Collection<FreeTransportRequestStatus> statuses);

    @Modifying(flushAutomatically = true)
    @Query("""
            update FreeTransportRequest r set r.status = :closed, r.updatedAt = :now
            where r.freeTransport.id = :transportId and r.status = :pending
            """)
    int closePending(@Param("transportId") UUID transportId,
                     @Param("pending") FreeTransportRequestStatus pending,
                     @Param("closed") FreeTransportRequestStatus closed, @Param("now") OffsetDateTime now);

    @Modifying(flushAutomatically = true)
    @Query("""
            update FreeTransportRequest r set r.status = :closed, r.updatedAt = :now
            where r.freeTransport.id = :transportId and r.status = :pending and r.date < :today
            """)
    int closePastDates(@Param("transportId") UUID transportId,
                       @Param("pending") FreeTransportRequestStatus pending,
                       @Param("closed") FreeTransportRequestStatus closed,
                       @Param("today") LocalDate today, @Param("now") OffsetDateTime now);
    List<FreeTransportRequest> findByFreeTransport_IdAndStatus(UUID transportId, FreeTransportRequestStatus status);

    @Query("""
        select r from FreeTransportRequest r where r.status = :pending and
        (r.date < :today or r.freeTransport.availableUntil <= :now
         or r.freeTransport.status <> :open or r.freeTransport.removedAt is not null)
        """)
    java.util.List<FreeTransportRequest> findPendingToClose(
            @Param("pending") FreeTransportRequestStatus pending,
            @Param("open") kg.attractor.sapargo.models.enums.FreeTransportStatus open,
            @Param("today") LocalDate today, @Param("now") OffsetDateTime now, Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("update FreeTransportRequest e set e.status = :closed, e.updatedAt = :now "
            + "where e.id = :id and e.status = :pending")
    int closeIfPending(@Param("id") UUID id, @Param("pending") FreeTransportRequestStatus pending,
            @Param("closed") FreeTransportRequestStatus closed,
            @Param("now") OffsetDateTime now);
}
