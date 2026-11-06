
package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.RideOffer;
import kg.attractor.sapargo.models.enums.RideOfferStatus;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;


public interface RideOfferRepository extends JpaRepository<RideOffer, UUID> {

    boolean existsByRideRequest_IdAndDriver_IdAndStatus(
            UUID rideRequestId,
            UUID driverId,
            RideOfferStatus status
    );

    boolean existsByRideRequest_IdAndDriver_IdAndStatusIn(
            UUID rideRequestId,
            UUID driverId,
            Collection<RideOfferStatus> statuses
    );

    @Query("""
        select o.rideRequest.id from RideOffer o
        where o.id = :id
        """)
    Optional<UUID> findRideRequestIdById(@Param("id") UUID id);

    @Query("""
        select o from RideOffer o
        join fetch o.driver
        where o.rideRequest.id = :rideRequestId
        order by o.createdAt desc, o.id desc
        """)
    Page<RideOffer> findByRideRequestId(
            @Param("rideRequestId") UUID rideRequestId,
            Pageable pageable
    );

    @Query("""
        select o from RideOffer o
        where o.driver.id = :driverId
        order by o.createdAt desc, o.id desc
        """)
    Page<RideOffer> findByDriverId(
            @Param("driverId") UUID driverId,
            Pageable pageable
    );

    @Query("""
    select o from RideOffer o
    where o.driver.id = :driverId
      and o.status in :activeOfferStatuses
      and o.rideRequest.status in :activeRequestStatuses
      and o.rideRequest.departureAt > :now
    order by o.createdAt desc, o.id desc
    """)
    Page<RideOffer> findActiveByDriver(
            @Param("driverId") UUID driverId,
            @Param("activeOfferStatuses") Collection<RideOfferStatus> activeOfferStatuses,
            @Param("activeRequestStatuses") Collection<RideRequestStatus> activeRequestStatuses,
            @Param("now") OffsetDateTime now,
            Pageable pageable
    );

    @Query("""
    select o from RideOffer o
    where o.driver.id = :driverId
      and (
          o.status in :historyOfferStatuses
          or o.rideRequest.status in :historyRequestStatuses
          or o.rideRequest.departureAt <= :now
      )
    order by o.createdAt desc, o.id desc
    """)
    Page<RideOffer> findHistoryByDriver(
            @Param("driverId") UUID driverId,
            @Param("historyOfferStatuses") Collection<RideOfferStatus> historyOfferStatuses,
            @Param("historyRequestStatuses") Collection<RideRequestStatus> historyRequestStatuses,
            @Param("now") OffsetDateTime now,
            Pageable pageable
    );

    @Query("""
        select o from RideOffer o
        where o.rideRequest.id = :rideRequestId
          and o.status = :status
        """)
    List<RideOffer> findByRideRequestIdAndStatus(
            @Param("rideRequestId") UUID rideRequestId,
            @Param("status") RideOfferStatus status
    );
    @Query("""
        select o from RideOffer o where o.status = :pending and
        (o.rideRequest.departureAt <= :now or o.rideRequest.status <> :open
         or o.rideRequest.removedAt is not null)
        """)
    List<RideOffer> findPendingToClose(@Param("pending") RideOfferStatus pending,
            @Param("open") RideRequestStatus open, @Param("now") OffsetDateTime now, Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("update RideOffer e set e.status = :closed, e.updatedAt = :now "
            + "where e.id = :id and e.status = :pending")
    int closeIfPending(@Param("id") UUID id, @Param("pending") RideOfferStatus pending,
            @Param("closed") RideOfferStatus closed,
            @Param("now") OffsetDateTime now);
}
