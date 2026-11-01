package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    long countByIdIn(Collection<UUID> ids);

    @Query("select u.sessionVersion from User u where lower(u.email) = lower(:email)")
    Optional<Integer> findSessionVersionByEmail(@Param("email") String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    @Query(nativeQuery = true, value = """
        select u.* from users u
        where lower(u.name collate "und-x-icu") like :text escape '!'
           or lower(u.email collate "und-x-icu") like :text escape '!'
           or u.phone like :phone escape '!'
        order by u.created_at desc, u.id desc
        """, countQuery = """
        select count(*) from users u
        where lower(u.name collate "und-x-icu") like :text escape '!'
           or lower(u.email collate "und-x-icu") like :text escape '!'
           or u.phone like :phone escape '!'
        """)
    Page<User> searchForAdmin(@Param("text") String text, @Param("phone") String phone, Pageable pageable);
}
