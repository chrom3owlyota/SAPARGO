package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.ParcelOffer;
import kg.attractor.sapargo.models.enums.ParcelOfferStatus;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;


public interface ParcelOfferRepository extends JpaRepository<ParcelOffer, UUID> {
    @Query("select o.parcelOrder.id from ParcelOffer o where o.id = :id")
    Optional<UUID> findParcelOrderIdById(@Param("id") UUID id);

    boolean existsByParcelOrder_IdAndVehicle_Owner_IdAndStatusIn(
            UUID parcelOrderId, UUID ownerId, Collection<ParcelOfferStatus> statuses);

    List<ParcelOffer> findByParcelOrder_IdAndStatus(UUID parcelOrderId, ParcelOfferStatus status);

    @EntityGraph(attributePaths = {"parcelOrder", "parcelOrder.sender", "vehicle", "vehicle.owner"})
    Page<ParcelOffer> findByParcelOrder_Id(UUID parcelOrderId, Pageable pageable);

    @EntityGraph(attributePaths = {"parcelOrder", "parcelOrder.sender", "vehicle", "vehicle.owner"})
    Page<ParcelOffer> findByVehicle_Owner_Id(UUID ownerId, Pageable pageable);

    @EntityGraph(attributePaths = {"parcelOrder", "parcelOrder.sender", "vehicle", "vehicle.owner"})
    @Query(value = """
          select o from ParcelOffer o
          where o.vehicle.owner.id = :ownerId
            and (o.status = :pending or (o.status = :accepted and o.parcelOrder.status = :selected))
          """, countQuery = """
          select count(o) from ParcelOffer o
          where o.vehicle.owner.id = :ownerId
            and (o.status = :pending or (o.status = :accepted and o.parcelOrder.status = :selected))
          """)
    Page<ParcelOffer> findActiveByOwner(@Param("ownerId") UUID ownerId,
            @Param("pending") ParcelOfferStatus pending, @Param("accepted") ParcelOfferStatus accepted,
            @Param("selected") ParcelOrderStatus selected, Pageable pageable);

    @EntityGraph(attributePaths = {"parcelOrder", "parcelOrder.sender", "vehicle", "vehicle.owner"})
    @Query(value = """
          select o from ParcelOffer o
          where o.vehicle.owner.id = :ownerId
            and not (o.status = :pending or (o.status = :accepted and o.parcelOrder.status = :selected))
          """, countQuery = """
          select count(o) from ParcelOffer o
          where o.vehicle.owner.id = :ownerId
            and not (o.status = :pending or (o.status = :accepted and o.parcelOrder.status = :selected))
          """)
    Page<ParcelOffer> findHistoryByOwner(@Param("ownerId") UUID ownerId,
            @Param("pending") ParcelOfferStatus pending, @Param("accepted") ParcelOfferStatus accepted,
            @Param("selected") ParcelOrderStatus selected, Pageable pageable);

    @EntityGraph(attributePaths = {"parcelOrder", "parcelOrder.sender", "vehicle", "vehicle.owner"})
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ParcelOffer o where o.id = :id")
    Optional<ParcelOffer> findByIdForUpdate(@Param("id") UUID id);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
          update ParcelOffer o set o.status = :closed, o.updatedAt = CURRENT_TIMESTAMP
          where o.status = :pending and o.parcelOrder.status = :open and o.parcelOrder.deliveryDate < :today
          """)
    int closeExpired(@Param("pending") ParcelOfferStatus pending,
            @Param("closed") ParcelOfferStatus closed, @Param("open") ParcelOrderStatus open,
            @Param("today") LocalDate today);
    @Query("""
        select o from ParcelOffer o where o.status = :pending and
        (o.parcelOrder.deliveryDate < :today or o.parcelOrder.status <> :open
         or o.parcelOrder.removedAt is not null)
        """)
    List<ParcelOffer> findPendingToClose(@Param("pending") ParcelOfferStatus pending,
            @Param("open") ParcelOrderStatus open, @Param("today") LocalDate today,
            Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("update ParcelOffer e set e.status = :closed, e.updatedAt = :now "
            + "where e.id = :id and e.status = :pending")
    int closeIfPending(@Param("id") UUID id, @Param("pending") ParcelOfferStatus pending,
            @Param("closed") ParcelOfferStatus closed,
            @Param("now") OffsetDateTime now);
}
