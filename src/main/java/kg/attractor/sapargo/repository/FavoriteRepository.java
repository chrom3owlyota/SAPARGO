package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.Favorite;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.FavoriteListingType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FavoriteRepository extends JpaRepository<Favorite, UUID> {

    List<Favorite> findAllByUserOrderByCreatedAtDesc(User user);

    Optional<Favorite> findByUserAndListingTypeAndListingId(
            User user,
            FavoriteListingType listingType,
            UUID listingId
    );

    boolean existsByUserAndListingTypeAndListingId(
            User user,
            FavoriteListingType listingType,
            UUID listingId
    );

    void deleteByUserAndListingTypeAndListingId(
            User user,
            FavoriteListingType listingType,
            UUID listingId
    );

    @Modifying
    @Query(value = """
        INSERT INTO favorites (id, user_id, listing_type, listing_id)
        VALUES (:id, :userId, :listingType, :listingId)
        ON CONFLICT (user_id, listing_type, listing_id) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("userId") UUID userId,
            @Param("listingType") String listingType,
            @Param("listingId") UUID listingId
    );
}
