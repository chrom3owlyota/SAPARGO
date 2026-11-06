package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.CargoOffer;
import kg.attractor.sapargo.models.enums.CargoOfferStatus;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;


public interface CargoOfferRepository extends JpaRepository<CargoOffer, UUID> {
    @EntityGraph(attributePaths = {"cargoRequest", "cargoRequest.client", "vehicle", "vehicle.owner"})
    List<CargoOffer> findAllByOrderByIdDesc();

    @Query("select o.cargoRequest.id from CargoOffer o where o.id = :id")
    Optional<UUID> findCargoRequestIdById(@Param("id") UUID id);

    boolean existsByCargoRequest_IdAndVehicle_Owner_IdAndStatusIn(
            UUID cargoRequestId, UUID ownerId, Collection<CargoOfferStatus> statuses);

    List<CargoOffer> findByCargoRequest_IdAndStatus(UUID cargoRequestId, CargoOfferStatus status);

    @EntityGraph(attributePaths = {"cargoRequest", "cargoRequest.client", "vehicle", "vehicle.owner"})
    Page<CargoOffer> findByCargoRequest_Id(UUID cargoRequestId, Pageable pageable);

    @EntityGraph(attributePaths = {"cargoRequest", "cargoRequest.client", "vehicle", "vehicle.owner"})
    Page<CargoOffer> findByVehicle_Owner_Id(UUID ownerId, Pageable pageable);

    @EntityGraph(attributePaths = {"cargoRequest", "cargoRequest.client", "vehicle", "vehicle.owner"})
    @Query(value = """
          select o from CargoOffer o
          where o.vehicle.owner.id = :ownerId
            and (o.status = :pending or (o.status = :accepted and o.cargoRequest.status = :selected))
          """, countQuery = """
          select count(o) from CargoOffer o
          where o.vehicle.owner.id = :ownerId
            and (o.status = :pending or (o.status = :accepted and o.cargoRequest.status = :selected))
          """)
    Page<CargoOffer> findActiveByOwner(@Param("ownerId") UUID ownerId, @Param("pending") CargoOfferStatus pending,
            @Param("accepted") CargoOfferStatus accepted, @Param("selected") CargoRequestStatus selected,
            Pageable pageable);

    @EntityGraph(attributePaths = {"cargoRequest", "cargoRequest.client", "vehicle", "vehicle.owner"})
    @Query(value = """
          select o from CargoOffer o
          where o.vehicle.owner.id = :ownerId
            and not (o.status = :pending or (o.status = :accepted and o.cargoRequest.status = :selected))
          """, countQuery = """
          select count(o) from CargoOffer o
          where o.vehicle.owner.id = :ownerId
            and not (o.status = :pending or (o.status = :accepted and o.cargoRequest.status = :selected))
          """)
    Page<CargoOffer> findHistoryByOwner(@Param("ownerId") UUID ownerId, @Param("pending") CargoOfferStatus pending,
            @Param("accepted") CargoOfferStatus accepted, @Param("selected") CargoRequestStatus selected,
            Pageable pageable);

    @Query("""
          select count(o) from CargoOffer o
          where o.vehicle.owner.id = :ownerId and o.status = :accepted and o.cargoRequest.status = :completed
          """)
    long countCompletedAsDriver(@Param("ownerId") UUID ownerId, @Param("accepted") CargoOfferStatus accepted,
            @Param("completed") CargoRequestStatus completed);

    @Query("""
          select count(o) > 0 from CargoOffer o
          where o.vehicle.id = :vehicleId
            and ((o.status = :pending and o.cargoRequest.status = :open and o.cargoRequest.departureAt > :now)
              or (o.status = :accepted and o.cargoRequest.status = :selected))
          """)
    boolean isVehicleInUse(@Param("vehicleId") UUID vehicleId, @Param("now") OffsetDateTime now,
            @Param("pending") CargoOfferStatus pending, @Param("accepted") CargoOfferStatus accepted,
            @Param("open") CargoRequestStatus open, @Param("selected") CargoRequestStatus selected);
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
          update CargoOffer o set o.status = :closed, o.updatedAt = :now
          where o.status = :pending and o.cargoRequest.id in
          (select c.id from CargoRequest c where c.status = :open and c.departureAt <= :now)
          """)
    int closeExpired(@Param("now") OffsetDateTime now,
            @Param("pending") CargoOfferStatus pending,
            @Param("closed") CargoOfferStatus closed,
            @Param("open") kg.attractor.sapargo.models.enums.CargoRequestStatus open);
    @Query("""
        select o from CargoOffer o where o.status = :pending and
        (o.cargoRequest.departureAt <= :now or o.cargoRequest.status <> :open
         or o.cargoRequest.removedAt is not null)
        """)
    List<CargoOffer> findPendingToClose(@Param("pending") CargoOfferStatus pending,
            @Param("open") CargoRequestStatus open, @Param("now") OffsetDateTime now,
            Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("update CargoOffer e set e.status = :closed, e.updatedAt = :now "
            + "where e.id = :id and e.status = :pending")
    int closeIfPending(@Param("id") UUID id, @Param("pending") CargoOfferStatus pending,
            @Param("closed") CargoOfferStatus closed,
            @Param("now") OffsetDateTime now);
}
