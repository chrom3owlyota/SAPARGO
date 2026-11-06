package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.Photo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PhotoRepository extends JpaRepository<Photo, UUID> {
    List<Photo> findByProfileOwner_IdOrderByCreatedAtAscIdAsc(UUID ownerId);
    List<Photo> findByVehicle_IdOrderByCreatedAtAscIdAsc(UUID ownerId);
    List<Photo> findByCargoRequest_IdOrderByCreatedAtAscIdAsc(UUID ownerId);
    List<Photo> findByParcelOrder_IdOrderByCreatedAtAscIdAsc(UUID ownerId);
    List<Photo> findByParcelRequest_IdOrderByCreatedAtAscIdAsc(UUID ownerId);

    List<Photo> findByComplaint_IdOrderByCreatedAtAscIdAsc(UUID ownerId);
    long countByComplaint_Id(UUID ownerId);

    long countByVehicle_Id(UUID ownerId);
    long countByCargoRequest_Id(UUID ownerId);
    long countByParcelOrder_Id(UUID ownerId);
    long countByParcelRequest_Id(UUID ownerId);

    List<Photo> findByProfileOwner_Id(UUID ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Photo p where p.id = :id")
    Optional<Photo> findByIdForUpdate(@Param("id") UUID id);
}
