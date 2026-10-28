package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.Favorite;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.FavoriteListingType;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
