package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.enums.ParcelRequestStatus;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import kg.attractor.sapargo.models.enums.TripStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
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
          and (:minSeats is null or (t.offeredSeats -
                (select count(p) from PassengerRequest p where p.trip = t and p.status = :confirmed)) >= :minSeats)
          and (:maxPrice is null or (:parcelsOnly = true and (t.parcelPrice is null or t.parcelPrice <= :maxPrice))
            or (:parcelsOnly = false and (t.pricePerPassenger is null or t.pricePerPassenger <= :maxPrice)))
          and (:vehicleType is null or t.vehicle.type = :vehicleType)
          and (:allowsAnimals is null or t.allowsAnimals = :allowsAnimals)
          and t.removedAt is null and t.vehicle.restrictedAt is null
          and not exists (select r.id from UserRestriction r where r.user = t.driver
            and r.liftedAt is null and (r.endsAt is null or r.endsAt > current_timestamp))
        """)
    Page<Trip> search(@Param("status") TripStatus status, @Param("now") OffsetDateTime now,
                      @Param("fromKey") String fromKey, @Param("toKey") String toKey,
                      @Param("filterDate") boolean filterDate, @Param("dateFrom") OffsetDateTime dateFrom,
                      @Param("dateTo") OffsetDateTime dateTo, @Param("parcelsOnly") boolean parcelsOnly,
                      @Param("confirmed") PassengerRequestStatus confirmed,
                      @Param("minSeats") Integer minSeats, @Param("maxPrice") BigDecimal maxPrice,
                      @Param("vehicleType") String vehicleType,
                      @Param("allowsAnimals") Boolean allowsAnimals, Pageable pageable);

    default Page<Trip> search(TripStatus status, OffsetDateTime now, String fromKey, String toKey,
                              boolean filterDate, OffsetDateTime dateFrom, OffsetDateTime dateTo,
                              boolean parcelsOnly, PassengerRequestStatus confirmed, Integer minSeats,
                              BigDecimal maxPrice, String vehicleType, Pageable pageable) {
        return search(status, now, fromKey, toKey, filterDate, dateFrom, dateTo, parcelsOnly,
                confirmed, minSeats, maxPrice, vehicleType, null, pageable);
    }

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Trip t where t.id = :id")
    Optional<Trip> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"driver", "vehicle"})
    Page<Trip> findByDriver_Id(UUID ownerId, Pageable pageable);

    @EntityGraph(attributePaths = {"driver", "vehicle"})
    @Query(value = """
        select t from Trip t
        where t.driver.id = :driverId
          and t.status = :published and (t.departureAt > :now
            or exists (select p.id from PassengerRequest p where p.trip = t and p.status = :passengerConfirmed)
            or exists (select r.id from ParcelRequest r where r.trip = t and r.status = :parcelConfirmed))
        """, countQuery = """
        select count(t) from Trip t
        where t.driver.id = :driverId
          and t.status = :published and (t.departureAt > :now
            or exists (select p.id from PassengerRequest p where p.trip = t and p.status = :passengerConfirmed)
            or exists (select r.id from ParcelRequest r where r.trip = t and r.status = :parcelConfirmed))
        """)
    Page<Trip> findActiveByDriver(@Param("driverId") UUID driverId, @Param("now") OffsetDateTime now,
            @Param("published") TripStatus published,
            @Param("passengerConfirmed") PassengerRequestStatus passengerConfirmed,
            @Param("parcelConfirmed") ParcelRequestStatus parcelConfirmed, Pageable pageable);

    @EntityGraph(attributePaths = {"driver", "vehicle"})
    @Query(value = """
        select t from Trip t
        where t.driver.id = :driverId
          and not (t.status = :published and (t.departureAt > :now
              or exists (select p.id from PassengerRequest p where p.trip = t and p.status = :passengerConfirmed)
              or exists (select r.id from ParcelRequest r where r.trip = t and r.status = :parcelConfirmed)))
        """, countQuery = """
        select count(t) from Trip t
        where t.driver.id = :driverId
          and not (t.status = :published and (t.departureAt > :now
              or exists (select p.id from PassengerRequest p where p.trip = t and p.status = :passengerConfirmed)
              or exists (select r.id from ParcelRequest r where r.trip = t and r.status = :parcelConfirmed)))
        """)
    Page<Trip> findHistoryByDriver(@Param("driverId") UUID driverId, @Param("now") OffsetDateTime now,
            @Param("published") TripStatus published,
            @Param("passengerConfirmed") PassengerRequestStatus passengerConfirmed,
            @Param("parcelConfirmed") ParcelRequestStatus parcelConfirmed, Pageable pageable);

    long countByDriver_IdAndStatus(UUID driverId, TripStatus status);

    boolean existsByVehicle_IdAndStatusAndDepartureAtAfter(UUID vehicleId, TripStatus status, OffsetDateTime now);
}
