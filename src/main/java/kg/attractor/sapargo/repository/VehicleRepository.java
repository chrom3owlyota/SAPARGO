package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.Vehicle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {
    Optional<Vehicle> findByOwner_Id(UUID ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.owner.id = :ownerId")
    Optional<Vehicle> findByOwnerIdForUpdate(@Param("ownerId") UUID ownerId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.id = :id")
    Optional<Vehicle> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByOwner_Id(UUID ownerId);
    boolean existsByLicensePlate(String licensePlate);
    boolean existsByLicensePlateAndIdNot(String licensePlate, UUID id);

    @EntityGraph(attributePaths = {"owner", "restrictedBy"})
    @Query(value = """
            select v from Vehicle v join v.owner o
            where (:text = '' or lower(replace(replace(v.licensePlate, ' ', ''), '-', '')) like :plate escape '!'
                or lower(o.name) like :text escape '!' or o.name like :raw escape '!'
                or lower(o.email) like :text escape '!'
                or (:phone <> '' and o.phone like :phone) or cast(v.id as string) = :exact)
              and (:type = '' or v.type = :type)
              and (:status = '' or (:status = 'RESTRICTED' and v.restrictedAt is not null)
                or (:status = 'ACTIVE' and v.restrictedAt is null))
            order by v.createdAt desc, v.id desc
            """, countQuery = """
            select count(v) from Vehicle v join v.owner o
            where (:text = '' or lower(replace(replace(v.licensePlate, ' ', ''), '-', '')) like :plate escape '!'
                or lower(o.name) like :text escape '!' or o.name like :raw escape '!'
                or lower(o.email) like :text escape '!'
                or (:phone <> '' and o.phone like :phone) or cast(v.id as string) = :exact)
              and (:type = '' or v.type = :type)
              and (:status = '' or (:status = 'RESTRICTED' and v.restrictedAt is not null)
                or (:status = 'ACTIVE' and v.restrictedAt is null))
            """)
    Page<Vehicle> searchForAdmin(@Param("text") String text, @Param("raw") String raw, @Param("plate") String plate,
                                 @Param("phone") String phone, @Param("exact") String exact,
                                 @Param("type") String type, @Param("status") String status, Pageable pageable);
    boolean existsByLicensePlateIgnoreCase(String licensePlate);

    @Query(value = """
            select exists (
                select 1 from trips t where t.vehicle_id = :id and t.status = 'PUBLISHED'
                  and (t.departure_at > current_timestamp
                    or exists (select 1 from passenger_requests p where p.trip_id = t.id and p.status = 'CONFIRMED')
                    or exists (select 1 from parcel_requests p where p.trip_id = t.id and p.status = 'CONFIRMED'))
                union all
                select 1 from cargo_offers o join cargo_requests c on c.id = o.cargo_request_id
                  where o.vehicle_id = :id and (
                    (o.status = 'PENDING' and c.status = 'OPEN' and c.departure_at > current_timestamp)
                    or (o.status = 'ACCEPTED' and c.status = 'DRIVER_SELECTED'))
                union all
                select 1 from parcel_offers o join parcel_orders p on p.id = o.parcel_order_id
                  where o.vehicle_id = :id and (
                    (o.status = 'PENDING' and p.status = 'OPEN'
                      and p.delivery_date >= cast(current_timestamp at time zone 'Asia/Bishkek' as date))
                    or (o.status = 'ACCEPTED' and p.status = 'DRIVER_SELECTED'))
                union all
                select 1 from ride_offers o join ride_requests r on r.id = o.ride_request_id
                  join vehicles v on v.owner_id = o.driver_id
                  where v.id = :id and (
                    (o.status = 'PENDING' and r.status = 'OPEN' and r.departure_at > current_timestamp)
                    or (o.status = 'ACCEPTED' and r.status = 'DRIVER_SELECTED'))
                union all
                select 1 from free_transports f where f.vehicle_id = :id and (
                    (f.status = 'OPEN' and f.available_until > current_timestamp)
                    or exists (select 1 from free_transport_requests r
                      where r.free_transport_id = f.id and r.status = 'ACCEPTED'))
            )
            """, nativeQuery = true)
    boolean isInUse(@Param("id") UUID vehicleId);
}
