package kg.attractor.sapargo.config;

import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Component
public class AdminAccountInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminAccountInitializer.class);

    private final UserRepository users;
    private final RoleRepository roles;
    private final String adminEmail;

    public AdminAccountInitializer(UserRepository users, RoleRepository roles,
                                   @Value("${sapargo.admin.email:}") String adminEmail) {
        this.users = users;
        this.roles = roles;
        this.adminEmail = adminEmail;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        grantAdmin(adminEmail);
    }

    @Transactional
    public boolean grantAdmin(String email) {
        if (email == null || email.isBlank()) return false;
        Optional<User> user = users.findByEmailIgnoreCase(email.trim());
        if (user.isEmpty()) {
            log.warn("Administrator account {} is not registered", email.trim());
            return false;
        }
        Role admin = roles.findByRoleName(RoleName.ADMIN).orElseThrow();
        user.get().addRole(admin);
        users.saveAndFlush(user.get());
        log.info("Administrator role is assigned to {}", user.get().getEmail());
        return true;
    }
}
