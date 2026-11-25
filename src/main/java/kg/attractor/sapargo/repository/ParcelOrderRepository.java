package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.ParcelOrder;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.math.BigDecimal;
import kg.attractor.sapargo.models.enums.VehicleType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParcelOrderRepository extends JpaRepository<ParcelOrder, UUID> {
    @EntityGraph(attributePaths = "sender")
    @Query("""
            select p from ParcelOrder p
            where p.status = :status and p.deliveryDate >= :today
              and p.from.localityKey = coalesce(:fromKey, p.from.localityKey)
              and p.to.localityKey = coalesce(:toKey, p.to.localityKey)
              and p.deliveryDate = coalesce(:date, p.deliveryDate)
              and (:maxPrice is null or p.budget <= :maxPrice)
              and (:vehicleType is null or p.vehicleType is null or p.vehicleType = :vehicleType)
              and p.removedAt is null and not exists (select r.id from UserRestriction r where r.user = p.sender
                and r.liftedAt is null and (r.endsAt is null or r.endsAt > current_timestamp))
            """)
    Page<ParcelOrder> search(@Param("status") ParcelOrderStatus status,
            @Param("today") LocalDate today, @Param("fromKey") String fromKey,
            @Param("toKey") String toKey, @Param("date") LocalDate date,
            @Param("vehicleType") VehicleType vehicleType, @Param("maxPrice") BigDecimal maxPrice, Pageable pageable);

    default Page<ParcelOrder> search(ParcelOrderStatus status, LocalDate today, String fromKey,
            String toKey, LocalDate date, Pageable pageable) {
        return search(status, today, fromKey, toKey, date, null, null, pageable);
    }

    @EntityGraph(attributePaths = "sender")
    @Query("""
            select p from ParcelOrder p
            where p.status = :status and p.deliveryDate >= :today
              and p.deliveryDate >= :dateFrom and p.deliveryDate <= :dateTo
              and p.from.localityKey = :fromKey and p.to.localityKey = :toKey
              and p.sender.id <> :driverId
              and p.removedAt is null and not exists (select r.id from UserRestriction r where r.user = p.sender
                and r.liftedAt is null and (r.endsAt is null or r.endsAt > current_timestamp))
            order by p.deliveryDate asc, p.id asc
            """)
    List<ParcelOrder> findTripMatches(@Param("status") ParcelOrderStatus status, @Param("today") LocalDate today,
            @Param("dateFrom") LocalDate dateFrom, @Param("dateTo") LocalDate dateTo,
            @Param("fromKey") String fromKey, @Param("toKey") String toKey,
            @Param("driverId") UUID driverId, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = "sender")
    Optional<ParcelOrder> findById(UUID id);

    @EntityGraph(attributePaths = "sender")
    Page<ParcelOrder> findBySender_Id(UUID senderId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ParcelOrder p where p.id = :id")
    Optional<ParcelOrder> findByIdForUpdate(@Param("id") UUID id);
}
