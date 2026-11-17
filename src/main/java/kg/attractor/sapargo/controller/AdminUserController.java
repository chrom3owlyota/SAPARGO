package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.AdminUserResponse;
import kg.attractor.sapargo.dto.AdminUserSummaryResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.service.AdminUserService;
import kg.attractor.sapargo.models.enums.RoleName;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class AdminUserController {
    private final AdminUserService adminUsers;

    public AdminUserController(AdminUserService adminUsers) {
        this.adminUsers = adminUsers;
    }

    @GetMapping("/api/admin/users")
    public PageResponse<AdminUserSummaryResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) RoleName role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminUsers.search(q, role, page, size);
    }

    @GetMapping("/api/admin/users/{id}")
    public AdminUserResponse findById(@PathVariable UUID id) {
        return adminUsers.findById(id);
    }
}
