package kg.attractor.sapargo.repository;


import kg.attractor.sapargo.models.CargoOffer;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CargoOfferRepository extends JpaRepository<CargoOffer, UUID> {
    @EntityGraph(attributePaths = {"cargoRequest", "vehicle", "vehicle.owner"})
    List<CargoOffer> findAllByOrderByIdDesc();
}
