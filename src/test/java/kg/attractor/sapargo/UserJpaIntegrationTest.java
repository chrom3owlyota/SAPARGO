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
