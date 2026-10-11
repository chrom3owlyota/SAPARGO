package kg.attractor.sapargo;

import jakarta.persistence.EntityManager;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class UserJpaIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @Transactional
    void shouldPersistUserWithUuidAndRole() {
        Role role = roleRepository.findByRoleName(RoleName.CLIENT)
                .orElseThrow();

        User user = new User();
        user.setName("JPA Test User");
        user.setEmail("jpa-test-" + UUID.randomUUID() + "@example.com");
        user.setPassword("test-password");
        user.setLanguage(Language.RU);
        user.addRole(role);

        User savedUser = userRepository.saveAndFlush(user);

        assertNotNull(savedUser.getId());
        assertNotNull(savedUser.getCreatedAt());
        assertNotNull(savedUser.getUpdatedAt());

        UUID userId = savedUser.getId();

        entityManager.clear();

        User foundUser = userRepository.findById(userId)
                .orElseThrow();

        assertEquals(userId, foundUser.getId());
        assertEquals("JPA Test User", foundUser.getName());
        assertEquals(Language.RU, foundUser.getLanguage());
        assertEquals(1, foundUser.getRoles().size());
        assertEquals(
                RoleName.CLIENT,
                foundUser.getRoles().get(0).getRoleName()
        );
    }

    @Test
    @Transactional
    void shouldNotAllowDuplicateEmail() {
        Role role = roleRepository.findByRoleName(RoleName.CLIENT)
                .orElseThrow();

        String email = "duplicate-" + UUID.randomUUID() + "@example.com";

        User first = createUser("First User", email, role);
        userRepository.saveAndFlush(first);

        User second = createUser("Second User", email, role);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> userRepository.saveAndFlush(second)
        );
    }

    private User createUser(String name, String email, Role role) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPassword("test-password");
        user.setLanguage(Language.RU);
        user.addRole(role);
        return user;
    }
}
