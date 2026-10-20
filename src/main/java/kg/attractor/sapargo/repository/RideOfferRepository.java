
package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.RideOffer;
import kg.attractor.sapargo.models.enums.RideOfferStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
        where o.rideRequest.id = :rideRequestId
          and o.status = :status
        """)
    List<RideOffer> findByRideRequestIdAndStatus(
            @Param("rideRequestId") UUID rideRequestId,
            @Param("status") RideOfferStatus status
    );
}
