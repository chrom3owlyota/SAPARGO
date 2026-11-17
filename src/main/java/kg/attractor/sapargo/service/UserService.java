package kg.attractor.sapargo.service;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;

import java.util.UUID;
import java.util.Optional;

public interface UserService {
    User findById(UUID id);
    void requireAllExist(java.util.Collection<UUID> ids);
    User findByIdForUpdate(UUID id);
    Optional<User> findOptionalByEmail(String email);
    User findByEmail(String email);
    boolean existsByEmail(String email);
    User create(String name, String email, String passwordHash, String phone, Language language, RoleName role);
    void addRole(User user, RoleName role);
    User save(User user);
    User getCurrentUser();
    User getCurrentUserForUpdate();
}
