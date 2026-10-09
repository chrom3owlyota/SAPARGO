package kg.attractor.sapargo.repository;



import kg.attractor.sapargo.models.ParcelRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParcelRequestRepository extends JpaRepository<ParcelRequest, UUID> {
    @EntityGraph(attributePaths = {"trip", "sender"})
    List<ParcelRequest> findAllByOrderByIdDesc();

    @Query("select p.trip.id from ParcelRequest p where p.id = :id")
    Optional<UUID> findTripIdById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"trip", "sender"})
    Page<ParcelRequest> findByTrip_Id(UUID tripId, Pageable pageable);

    @EntityGraph(attributePaths = {"trip", "sender"})
    Page<ParcelRequest> findBySender_Id(UUID senderId, Pageable pageable);
}