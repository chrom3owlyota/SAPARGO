package kg.attractor.sapargo.repository;


import kg.attractor.sapargo.models.PassengerRequest;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PassengerRequestRepository extends JpaRepository<PassengerRequest, UUID> {
    @EntityGraph(attributePaths = {"trip", "passenger"})
    List<PassengerRequest> findAllByOrderByIdDesc();
}
