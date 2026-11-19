package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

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

@Tag(name = "Администрирование · Пользователи")
@RestController
public class AdminUserController {
    private final AdminUserService adminUsers;

    public AdminUserController(AdminUserService adminUsers) {
        this.adminUsers = adminUsers;
    }

    @Operation(summary = "Найти пользователей",
            description = "Только ADMIN. q (имя, контакт или ID), role (CLIENT или DRIVER), page, size. 200 страница AdminUserSummaryResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (forbidden)")
    @GetMapping("/api/admin/users")
    public PageResponse<AdminUserSummaryResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) RoleName role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminUsers.search(q, role, page, size);
    }

    @Operation(summary = "Открыть профиль пользователя в админке",
            description = "Только ADMIN. 200 AdminUserResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (forbidden)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/admin/users/{id}")
    public AdminUserResponse findById(@PathVariable UUID id) {
        return adminUsers.findById(id);
    }
}
