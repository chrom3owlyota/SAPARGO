package kg.attractor.sapargo.repository;



import kg.attractor.sapargo.models.ParcelRequest;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ParcelRequestRepository extends JpaRepository<ParcelRequest, UUID> {
    @EntityGraph(attributePaths = {"trip", "sender"})
    List<ParcelRequest> findAllByOrderByIdDesc();
}
