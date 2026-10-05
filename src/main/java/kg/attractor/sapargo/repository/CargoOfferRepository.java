package kg.attractor.sapargo.repository;


import kg.attractor.sapargo.models.CargoOffer;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CargoOfferRepository extends JpaRepository<CargoOffer, Long> {
    @EntityGraph(attributePaths = {"cargoRequest", "vehicle", "vehicle.owner"})
    List<CargoOffer> findAllByOrderByIdDesc();
}
