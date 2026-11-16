package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.CancellationReview;
import kg.attractor.sapargo.models.enums.CancellationReviewStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CancellationReviewRepository extends JpaRepository<CancellationReview, UUID> {
    Optional<CancellationReview> findFirstByUser_IdAndStatus(UUID userId, CancellationReviewStatus status);

    Optional<CancellationReview> findFirstByUser_IdAndStatusOrderByDecidedAtDesc(UUID userId,
                                                                                 CancellationReviewStatus status);

    @EntityGraph(attributePaths = {"decidedBy"})
    List<CancellationReview> findByUser_IdAndStatusOrderByDecidedAtDesc(UUID userId, CancellationReviewStatus status);

    @EntityGraph(attributePaths = {"user"})
    Page<CancellationReview> findByStatusOrderByUpdatedAtDescIdDesc(CancellationReviewStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"user"})
    Page<CancellationReview> findAllByOrderByUpdatedAtDescIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"user", "decidedBy"})
    @Query("select r from CancellationReview r where r.id = :id")
    Optional<CancellationReview> findDetailed(@Param("id") UUID id);

    @Query("select r.user.id from CancellationReview r where r.id = :id")
    Optional<UUID> findUserId(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from CancellationReview r where r.id = :id")
    Optional<CancellationReview> findByIdForUpdate(@Param("id") UUID id);
}