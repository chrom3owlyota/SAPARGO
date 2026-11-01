
package kg.attractor.sapargo;

import kg.attractor.sapargo.models.Favorite;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.FavoriteListingType;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.FavoriteRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class FavoriteJpaIntegrationTest {

    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Test
    @Transactional
    void shouldSaveFavoriteAndIgnoreDuplicate() {
        User user = createUser();

        UUID listingId = UUID.randomUUID();

        int firstInsert = favoriteRepository.insertIfAbsent(
                UUID.randomUUID(),
                user.getId(),
                FavoriteListingType.TRIP.name(),
                listingId
        );

        int secondInsert = favoriteRepository.insertIfAbsent(
                UUID.randomUUID(),
                user.getId(),
                FavoriteListingType.TRIP.name(),
                listingId
        );

        assertEquals(1, firstInsert);
        assertEquals(0, secondInsert);

        assertEquals(
                1,
                favoriteRepository.findAllByUserOrderByCreatedAtDesc(user).size()
        );

        Favorite saved = favoriteRepository
                .findByUserAndListingTypeAndListingId(
                        user,
                        FavoriteListingType.TRIP,
                        listingId
                )
                .orElseThrow();

        assertNotNull(saved.getId());
        assertNotNull(saved.getCreatedAt());
        assertEquals(listingId, saved.getListingId());
    }

    @Test
    @Transactional
    void shouldKeepFavoritesSeparatedByUser() {
        User firstUser = createUser();
        User secondUser = createUser();

        UUID listingId = UUID.randomUUID();

        favoriteRepository.insertIfAbsent(
                UUID.randomUUID(),
                firstUser.getId(),
                FavoriteListingType.TRIP.name(),
                listingId
        );

        favoriteRepository.insertIfAbsent(
                UUID.randomUUID(),
                secondUser.getId(),
                FavoriteListingType.TRIP.name(),
                listingId
        );

        assertEquals(
                1,
                favoriteRepository.findAllByUserOrderByCreatedAtDesc(firstUser).size()
        );

        assertEquals(
                1,
                favoriteRepository.findAllByUserOrderByCreatedAtDesc(secondUser).size()
        );
    }

    private User createUser() {
        Role role = roleRepository.findByRoleName(RoleName.CLIENT)
                .orElseThrow();

        User user = new User();
        user.setName("Favorite Test User");
        user.setEmail("favorite-test-" + UUID.randomUUID() + "@example.com");
        user.setPassword("test-password");
        user.setLanguage(Language.RU);
        user.addRole(role);

        return userRepository.saveAndFlush(user);
    }
}
