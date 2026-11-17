package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.Complaint;
import kg.attractor.sapargo.models.enums.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface ComplaintRepository extends JpaRepository<Complaint, UUID> {
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<Complaint> findFirstByOrderTypeAndOrderIdAndStatusOrderByCreatedAtAsc(
            OrderType orderType, UUID orderId, ComplaintStatus status);

    Page<Complaint> findByAuthor_Id(UUID authorId, Pageable page);

    Optional<Complaint> findByIdAndAuthor_Id(UUID id, UUID authorId);

    boolean existsByAuthor_IdAndOrderTypeAndOrderIdAndStatusNot(UUID authorId, OrderType orderType,
                                                               UUID orderId, ComplaintStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Complaint c where c.id = :id")
    Optional<Complaint> lockById(UUID id);

    @Query("""
        select c from Complaint c
        where c.status = coalesce(:status, c.status) and c.reason = coalesce(:reason, c.reason)
          and c.createdAt >= coalesce(:since, c.createdAt)
          and (cast(:until as OffsetDateTime) is null or c.createdAt < :until)
          and (lower(c.author.name) like :pattern escape '!' or lower(c.subject.name) like :pattern escape '!'
               or lower(c.description) like :pattern escape '!' or cast(c.id as String) like :pattern escape '!')
        """)
    Page<Complaint> queue(ComplaintStatus status, ComplaintReason reason, OffsetDateTime since,
                          OffsetDateTime until, String pattern, Pageable page);
}
