package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.AdminUserResponse;
import kg.attractor.sapargo.dto.AdminUserSummaryResponse;
import kg.attractor.sapargo.dto.PageResponse;

import kg.attractor.sapargo.models.enums.RoleName;
import java.util.UUID;

public interface AdminUserService {
    PageResponse<AdminUserSummaryResponse> search(String query, RoleName role, int page, int size);
    AdminUserResponse findById(UUID id);
}
