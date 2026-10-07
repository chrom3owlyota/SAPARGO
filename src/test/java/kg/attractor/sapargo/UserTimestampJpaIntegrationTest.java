package kg.attractor.sapargo;

import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class UserTimestampJpaIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Test
    @Transactional
    void shouldUpdateUpdatedAtWhenUserChanges() throws InterruptedException {
        Role role = roleRepository.findByRoleName(RoleName.CLIENT)
                .orElseThrow();

        User user = new User();
        user.setName("Timestamp Test User");
        user.setEmail("timestamp-" + UUID.randomUUID() + "@example.com");
        user.setPassword("test-password");
        user.setLanguage(Language.RU);
        user.addRole(role);

        User savedUser = userRepository.saveAndFlush(user);

        assertNotNull(savedUser.getCreatedAt());
        assertNotNull(savedUser.getUpdatedAt());

        var initialUpdatedAt = savedUser.getUpdatedAt();

        Thread.sleep(1000);

        savedUser.setName("Updated Timestamp Test User");

        User updatedUser = userRepository.saveAndFlush(savedUser);

        assertNotNull(updatedUser.getUpdatedAt());
        assertTrue(
                updatedUser.getUpdatedAt().isAfter(initialUpdatedAt),
                "updatedAt should be changed after entity update"
        );
    }
}