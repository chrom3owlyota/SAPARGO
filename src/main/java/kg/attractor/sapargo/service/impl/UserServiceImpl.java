package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.repository.DriverBalanceRepository;

import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.validation.AccountRules;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.service.RoleService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;
import java.util.Optional;

@Service
public class UserServiceImpl implements UserService {
    private final UserRepository userRepository;
    private final RoleService roleService;
    private final DriverBalanceRepository balances;

    public UserServiceImpl(UserRepository userRepository, RoleService roleService,
                           DriverBalanceRepository balances) {
        this.userRepository = userRepository;
        this.roleService = roleService;
        this.balances = balances;
    }

    @Override
    @Transactional(readOnly = true)
    public void requireAllExist(java.util.Collection<UUID> ids) {
        if (userRepository.countByIdIn(ids) != ids.size()) throw OfferMapper.notFound();
    }

    @Override
    public User findById(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found"));
    }

    @Override
    public User findByEmail(String email) {
        return findOptionalByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found"));
    }

    @Override
    public Optional<User> findOptionalByEmail(String email) {
        return userRepository.findByEmailIgnoreCase(normalizeEmail(email));
    }

    @Override
    public User findByIdForUpdate(UUID id) {
        return userRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found"));
    }

    @Override
    public boolean existsByEmail(String email) {
        return userRepository.existsByEmailIgnoreCase(normalizeEmail(email));
    }

    @Override
    @Transactional
    public User create(String name, String email, String passwordHash, String phone,
                       Language language, RoleName role) {
        User user = new User();
        user.setName(AccountRules.normalizeName(name));
        user.setEmail(normalizeEmail(email));
        user.setPassword(passwordHash);
        user.setPhone(phone);
        user.setLanguage(language);
        addRole(user, role);
        return save(user);
    }

    @Override
    public void addRole(User user, RoleName roleName) {
        Role role = roleService.findByName(roleName);
        user.addRole(role);
    }

    @Override
    @Transactional
    public User save(User user) {
        User saved = userRepository.saveAndFlush(user);
        if (saved.getRoles().stream().anyMatch(role -> role.getRoleName() == RoleName.DRIVER)) {
            balances.createIfMissing(saved.getId());
        }
        return saved;
    }

    @Override
    public User getCurrentUser() {
        return findByEmail(currentEmail());
    }

    @Override
    public User getCurrentUserForUpdate() {
        return userRepository.findByEmailForUpdate(currentEmail())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found"));
    }

    private String currentEmail() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getPrincipal() == null
                || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "authentication_required");
        }
        return authentication.getName();
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
