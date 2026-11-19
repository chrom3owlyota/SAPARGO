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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findByEmailForUpdate(@Param("email") String email);

    String ADMIN_SEARCH = """
        from users u
        where (:role = '' or exists (select 1 from user_roles ur join roles r on r.id = ur.role_id
                                      where ur.user_id = u.id and r.role_name = :role))
          and (lower(u.name collate "und-x-icu") like :text escape '!'
            or lower(u.email collate "und-x-icu") like :text escape '!'
            or cast(u.id as text) like :text escape '!'
            or u.phone like :phone escape '!')
        """;
    @Query(nativeQuery = true, value = "select u.* " + ADMIN_SEARCH + " order by u.created_at desc, u.id desc",
            countQuery = "select count(*) " + ADMIN_SEARCH)
    Page<User> searchForAdmin(@Param("text") String text, @Param("phone") String phone,
                              @Param("role") String role, Pageable pageable);
}
