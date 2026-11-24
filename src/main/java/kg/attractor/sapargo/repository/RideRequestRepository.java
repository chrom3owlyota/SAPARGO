package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.RideRequest;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.math.BigDecimal;
import kg.attractor.sapargo.models.enums.VehicleType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RideRequestRepository extends JpaRepository<RideRequest, UUID> {

    @EntityGraph(attributePaths = "passenger")
    @Query(value = """
        select r from RideRequest r
        where r.status = :status and r.departureAt > :now
          and r.from.localityKey = coalesce(:fromKey, r.from.localityKey)
          and r.to.localityKey = coalesce(:toKey, r.to.localityKey)
          and (:filterDate = false or (r.departureAt >= :dateFrom and r.departureAt < :dateTo))
          and (:minSeats is null or r.passengers >= :minSeats)
          and (:maxPrice is null or r.desiredPrice <= :maxPrice)
          and (:vehicleType is null or r.vehicleType is null or r.vehicleType = :vehicleType)
          and r.removedAt is null and not exists (select x.id from UserRestriction x where x.user = r.passenger
            and x.liftedAt is null and (x.endsAt is null or x.endsAt > current_timestamp))
        """, countQuery = """
        select count(r) from RideRequest r
        where r.status = :status and r.departureAt > :now
          and r.from.localityKey = coalesce(:fromKey, r.from.localityKey)
          and r.to.localityKey = coalesce(:toKey, r.to.localityKey)
          and (:filterDate = false or (r.departureAt >= :dateFrom and r.departureAt < :dateTo))
          and (:minSeats is null or r.passengers >= :minSeats)
          and (:maxPrice is null or r.desiredPrice <= :maxPrice)
          and (:vehicleType is null or r.vehicleType is null or r.vehicleType = :vehicleType)
          and r.removedAt is null and not exists (select x.id from UserRestriction x where x.user = r.passenger
            and x.liftedAt is null and (x.endsAt is null or x.endsAt > current_timestamp))
        """)
    Page<RideRequest> search(@Param("status") RideRequestStatus status, @Param("now") OffsetDateTime now,
            @Param("fromKey") String fromKey, @Param("toKey") String toKey,
            @Param("filterDate") boolean filterDate, @Param("dateFrom") OffsetDateTime dateFrom,
            @Param("dateTo") OffsetDateTime dateTo, @Param("minSeats") Integer minSeats,
            @Param("maxPrice") BigDecimal maxPrice, @Param("vehicleType") VehicleType vehicleType, Pageable pageable);

    default Page<RideRequest> search(RideRequestStatus status, OffsetDateTime now, String fromKey, String toKey,
            boolean filterDate, OffsetDateTime dateFrom, OffsetDateTime dateTo, Pageable pageable) {
        return search(status, now, fromKey, toKey, filterDate, dateFrom, dateTo, null, null, null, pageable);
    }

    @EntityGraph(attributePaths = "passenger")
    @Query("""
        select r from RideRequest r
        where r.status = :status and r.departureAt > :now
          and r.departureAt >= :dateFrom and r.departureAt < :dateTo
          and r.from.localityKey = :fromKey and r.to.localityKey = :toKey
          and r.passenger.id <> :driverId and r.passengers <= :seats
          and r.removedAt is null and not exists (select x.id from UserRestriction x where x.user = r.passenger
            and x.liftedAt is null and (x.endsAt is null or x.endsAt > current_timestamp))
        order by r.departureAt asc, r.id asc
        """)
    List<RideRequest> findTripMatches(@Param("status") RideRequestStatus status, @Param("now") OffsetDateTime now,
            @Param("dateFrom") OffsetDateTime dateFrom, @Param("dateTo") OffsetDateTime dateTo,
            @Param("fromKey") String fromKey, @Param("toKey") String toKey,
            @Param("driverId") UUID driverId, @Param("seats") int seats, Pageable pageable);

    @EntityGraph(attributePaths = "passenger")
    Page<RideRequest> findByPassenger_Id(UUID passengerId, Pageable pageable);

    @EntityGraph(attributePaths = "passenger")
    @Query("select r from RideRequest r where r.id = :id")
    Optional<RideRequest> findWithPassengerById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RideRequest r where r.id = :id")
    Optional<RideRequest> findByIdForUpdate(@Param("id") UUID id);
}
