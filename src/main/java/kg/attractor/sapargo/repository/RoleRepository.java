package kg.attractor.sapargo.repository;


import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.enums.RoleName;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface RoleRepository extends JpaRepository<Role, UUID> {
    Optional<Role> findByRoleName(RoleName roleName);
}
