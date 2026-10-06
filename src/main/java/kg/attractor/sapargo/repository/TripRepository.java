package kg.attractor.sapargo.repository;


import kg.attractor.sapargo.models.Trip;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TripRepository extends JpaRepository<Trip, UUID> {
    @EntityGraph(attributePaths = {"driver", "vehicle"})
    List<Trip> findAllByOrderByDepartureAtAsc();
}
