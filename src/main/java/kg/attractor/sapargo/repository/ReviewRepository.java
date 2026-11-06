package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReviewRepository extends JpaRepository<Review, UUID>, JpaSpecificationExecutor<Review> {
    @Override
    @EntityGraph(attributePaths = {"author", "recipient", "hiddenBy"})
    Page<Review> findAll(Specification<Review> specification, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Review r where r.id = :id")
    Optional<Review> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            select r.id as id, r.author.id as authorId, r.author.name as authorName,
                   r.rating as rating, r.text as text, r.createdAt as createdAt
            from Review r where r.recipient.id = :recipientId and r.hiddenAt is null
            """)
    Page<ReviewDetails> findReceived(@Param("recipientId") UUID recipientId, Pageable pageable);

    @EntityGraph(attributePaths = "author")
    Optional<Review> findByAuthor_IdAndPassengerRequest_Id(UUID authorId, UUID requestId);

    @EntityGraph(attributePaths = "author")
    Optional<Review> findByAuthor_IdAndParcelRequest_Id(UUID authorId, UUID requestId);

    @EntityGraph(attributePaths = "author")
    Optional<Review> findByAuthor_IdAndCargoRequest_Id(UUID authorId, UUID requestId);

    @EntityGraph(attributePaths = "author")
    List<Review> findByAuthor_IdAndPassengerRequest_IdIn(UUID authorId, Collection<UUID> requestIds);

    @EntityGraph(attributePaths = "author")
    List<Review> findByAuthor_IdAndParcelRequest_IdIn(UUID authorId, Collection<UUID> requestIds);

    @EntityGraph(attributePaths = "author")
    List<Review> findByAuthor_IdAndCargoRequest_IdIn(UUID authorId, Collection<UUID> requestIds);

    @Query("""
            select r.recipient.id as userId, sum(r.rating) as points, count(r) as amount
            from Review r where r.recipient.id in :ids and r.hiddenAt is null group by r.recipient.id
            """)
    List<RatingTotals> ratings(@Param("ids") Collection<UUID> ids);

    interface ReviewDetails {
        UUID getId();
        UUID getAuthorId();
        String getAuthorName();
        short getRating();
        String getText();
        OffsetDateTime getCreatedAt();
    }

    interface RatingTotals {
        UUID getUserId();
        Long getPoints();
        Long getAmount();
    }

    @EntityGraph(attributePaths = "author")
    Optional<Review> findByAuthor_IdAndFreeTransportRequest_Id(UUID authorId, UUID requestId);

    @EntityGraph(attributePaths = "author")
    Optional<Review> findByAuthor_IdAndParcelOrder_Id(UUID authorId, UUID orderId);

    @EntityGraph(attributePaths = "author")
    Optional<Review> findByAuthor_IdAndRideRequest_Id(UUID authorId, UUID requestId);

    @EntityGraph(attributePaths = "author")
    List<Review> findByAuthor_IdAndFreeTransportRequest_IdIn(UUID authorId, Collection<UUID> requestIds);

    @EntityGraph(attributePaths = "author")
    List<Review> findByAuthor_IdAndParcelOrder_IdIn(UUID authorId, Collection<UUID> orderIds);

    @EntityGraph(attributePaths = "author")
    List<Review> findByAuthor_IdAndRideRequest_IdIn(UUID authorId, Collection<UUID> requestIds);
}
