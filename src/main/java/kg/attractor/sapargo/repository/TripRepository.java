package kg.attractor.sapargo.repository;


import kg.attractor.sapargo.models.Trip;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TripRepository extends JpaRepository<Trip, Long> {
    @EntityGraph(attributePaths = {"driver", "vehicle"})
    List<Trip> findAllByOrderByDepartureAtAsc();
}
