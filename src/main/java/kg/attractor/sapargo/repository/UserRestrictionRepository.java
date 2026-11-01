package kg.attractor.sapargo.repository;

import jakarta.persistence.LockModeType;
import kg.attractor.sapargo.models.UserRestriction;
import kg.attractor.sapargo.models.enums.RestrictionType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRestrictionRepository extends JpaRepository<UserRestriction, UUID> {
    @Query("""
        select r from UserRestriction r
        where r.user.id = :userId and r.liftedAt is null and (r.endsAt is null or r.endsAt > :now)
        order by r.createdAt desc, r.id desc
        """)
    List<UserRestriction> findActive(@Param("userId") UUID userId, @Param("now") OffsetDateTime now);

    @Query("""
        select r from UserRestriction r
        where r.user.id in :userIds and r.liftedAt is null and (r.endsAt is null or r.endsAt > :now)
        order by r.createdAt desc, r.id desc
        """)
    List<UserRestriction> findActiveByUsers(@Param("userIds") Collection<UUID> userIds, @Param("now") OffsetDateTime now);

    @EntityGraph(attributePaths = {"createdBy", "liftedBy"})
    List<UserRestriction> findByUser_IdOrderByCreatedAtDescIdDesc(UUID userId);

    Optional<UserRestriction> findByUser_IdAndTypeAndLiftedAtIsNull(UUID userId, RestrictionType type);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from UserRestriction r where r.id = :id")
    Optional<UserRestriction> findByIdForUpdate(@Param("id") UUID id);
}
