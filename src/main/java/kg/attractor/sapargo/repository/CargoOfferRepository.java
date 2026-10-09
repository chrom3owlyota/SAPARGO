package kg.attractor.sapargo.repository;


import kg.attractor.sapargo.models.CargoOffer;
import kg.attractor.sapargo.models.enums.CargoOfferStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CargoOfferRepository extends JpaRepository<CargoOffer, UUID> {
    @EntityGraph(attributePaths = {"cargoRequest", "vehicle", "vehicle.owner"})
    List<CargoOffer> findAllByOrderByIdDesc();

    @Query("select o.cargoRequest.id from CargoOffer o where o.id = :id")
    Optional<UUID> findCargoRequestIdById(@Param("id") UUID id);

    boolean existsByCargoRequest_IdAndVehicle_Owner_IdAndStatusIn(
            UUID cargoRequestId, UUID ownerId, Collection<CargoOfferStatus> statuses);

    List<CargoOffer> findByCargoRequest_IdAndStatus(UUID cargoRequestId, CargoOfferStatus status);

    @EntityGraph(attributePaths = {"cargoRequest", "vehicle", "vehicle.owner"})
    Page<CargoOffer> findByCargoRequest_Id(UUID cargoRequestId, Pageable pageable);

    @EntityGraph(attributePaths = {"cargoRequest", "vehicle", "vehicle.owner"})
    Page<CargoOffer> findByVehicle_Owner_Id(UUID ownerId, Pageable pageable);
}