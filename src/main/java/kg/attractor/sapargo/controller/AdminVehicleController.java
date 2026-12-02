package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AdminVehicleResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.service.AdminVehicleService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Администрирование · Транспорт")
@RestController
public class AdminVehicleController {
    private final AdminVehicleService vehicles;

    public AdminVehicleController(AdminVehicleService vehicles) {
        this.vehicles = vehicles;
    }

    @Operation(summary = "Найти автомобили",
            description = "Только ADMIN. q (госномер, имя, email или телефон владельца, ID автомобиля), type (код справочника VEHICLE_TYPE), status (ACTIVE или RESTRICTED), page, size. 200 страница AdminVehicleResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (forbidden)")
    @GetMapping("/api/admin/vehicles")
    public PageResponse<AdminVehicleResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return vehicles.search(q, type, status, page, size);
    }

    @Operation(summary = "Открыть автомобиль", description = "Только ADMIN. 200 AdminVehicleResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/admin/vehicles/{id}")
    public AdminVehicleResponse findById(@PathVariable UUID id) {
        return vehicles.findById(id);
    }

    @Operation(summary = "Ограничить использование автомобиля",
            description = "ADMIN + CSRF. ReasonRequest. Автомобиль нельзя использовать в новых публикациях и откликах, его открытые объявления скрываются из поиска. Действие записывается в журнал.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "409", description = "Ограничение уже действует (vehicle_restriction_active)")
    @PostMapping("/api/admin/vehicles/{id}/restriction")
    public AdminVehicleResponse restrict(@PathVariable UUID id,
                                         @Valid @RequestBody ReasonRequest request) {
        return vehicles.restrict(id, request.reason());
    }

    @Operation(summary = "Снять ограничение автомобиля",
            description = "ADMIN + CSRF. ReasonRequest. Действие записывается в журнал.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "409", description = "Ограничение не действует (vehicle_restriction_not_active)")
    @PostMapping("/api/admin/vehicles/{id}/restriction/lift")
    public AdminVehicleResponse lift(@PathVariable UUID id,
                                     @Valid @RequestBody ReasonRequest request) {
        return vehicles.lift(id, request.reason());
    }
}
