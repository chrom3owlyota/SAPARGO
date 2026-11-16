package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.OrderCancellation;
import kg.attractor.sapargo.models.enums.CancellationKind;
import kg.attractor.sapargo.models.enums.RoleName;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderCancellationRepository extends JpaRepository<OrderCancellation, UUID> {
    @Query("""
        select count(c) from OrderCancellation c
        where c.initiator.id = :userId and c.initiatorRole = :role and c.kind = :kind and c.excused = false
          and c.cancelledAt >= :from and c.cancelledAt <= :to
        """)
    long countCounted(@Param("userId") UUID userId, @Param("role") RoleName role, @Param("kind") CancellationKind kind,
                      @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    @EntityGraph(attributePaths = {"excusedBy"})
    @Query("""
        select c from OrderCancellation c
        where c.initiator.id = :userId and c.initiatorRole = :role and c.kind = :kind
          and c.cancelledAt >= :from and c.cancelledAt <= :to
        order by c.cancelledAt desc, c.id desc
        """)
    List<OrderCancellation> findInPeriod(@Param("userId") UUID userId, @Param("role") RoleName role,
                                         @Param("kind") CancellationKind kind, @Param("from") OffsetDateTime from,
                                         @Param("to") OffsetDateTime to);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from OrderCancellation c where c.id = :id")
    Optional<OrderCancellation> findByIdForUpdate(@Param("id") UUID id);
}