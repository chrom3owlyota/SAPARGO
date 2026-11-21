package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AdminRestrictionResponse;
import kg.attractor.sapargo.dto.AdminUserRestrictionsResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.dto.RestrictionCreateRequest;
import kg.attractor.sapargo.service.AdminRestrictionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Администрирование · Пользователи")
@RestController
public class AdminRestrictionController {
    private final AdminRestrictionService restrictions;

    public AdminRestrictionController(AdminRestrictionService restrictions) {
        this.restrictions = restrictions;
    }

    @Operation(summary = "Получить ограничения пользователя",
            description = "Только ADMIN. 200 `{\"active\":[AdminRestrictionResponse],\"history\":[AdminRestrictionResponse]}`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/admin/users/{id}/restrictions")
    public AdminUserRestrictionsResponse forUser(@PathVariable UUID id) {
        return restrictions.forUser(id);
    }

    @Operation(summary = "Ограничить действия или заблокировать вход",
            description = "Только ADMIN. RestrictionCreateRequest. 201 AdminRestrictionResponse.")
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (restriction_already_active, cannot_restrict_admin)")
    @PostMapping("/api/admin/users/{id}/restrictions")
    @ApiResponse(responseCode = "201", description = "Ограничение создано", useReturnTypeSchema = true)
    public ResponseEntity<AdminRestrictionResponse> restrict(@PathVariable UUID id,
                                                             @Valid @RequestBody RestrictionCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(restrictions.restrict(id, request));
    }

    @Operation(summary = "Снять ограничение",
            description = "Только ADMIN. `{\"reason\":\"...\"}`. 200 AdminRestrictionResponse со статусом LIFTED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (restriction_not_active)")
    @PostMapping("/api/admin/restrictions/{id}/lift")
    public AdminRestrictionResponse lift(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return restrictions.lift(id, request);
    }
}
