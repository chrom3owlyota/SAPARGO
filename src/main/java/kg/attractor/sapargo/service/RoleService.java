package kg.attractor.sapargo.service;

import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.enums.RoleName;

public interface RoleService {
    Role findByName(RoleName roleName);
}
