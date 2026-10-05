package kg.attractor.sapargo.repository;



import kg.attractor.sapargo.models.ParcelRequest;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ParcelRequestRepository extends JpaRepository<ParcelRequest, Long> {
    @EntityGraph(attributePaths = {"trip", "sender"})
    List<ParcelRequest> findAllByOrderByIdDesc();
}
