package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.AccountService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Мой профиль")
@RestController
@RequestMapping("/api/account")
public class AccountController {
    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @Operation(summary = "Получить свой профиль",
            description = "Для текущего пользователя. 200 AccountResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping
    public AccountResponse getAccount() {
        return accountService.getCurrentAccount();
    }

    @Operation(summary = "Изменить номер телефона",
            description = "Вошедший. PhoneUpdateRequest. 200 AccountResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @PatchMapping("/phone")
    public AccountResponse updatePhone(@Valid @RequestBody PhoneUpdateRequest request) {
        return accountService.updatePhone(request);
    }

    @Operation(summary = "Выбрать язык интерфейса",
            description = "Вошедший. LanguageUpdateRequest. 200 AccountResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @PatchMapping("/language")
    public AccountResponse updateLanguage(@Valid @RequestBody LanguageUpdateRequest request) {
        return accountService.updateLanguage(request);
    }

    @Operation(summary = "Изменить имя",
            description = "Вошедший. NameUpdateRequest. 200 AccountResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @PatchMapping("/name")
    public AccountResponse updateName(@Valid @RequestBody NameUpdateRequest request) {
        return accountService.updateName(request);
    }

    @Operation(summary = "Обновить автомобиль",
            description = "Вошедший владелец автомобиля. VehicleRequest. 200 VehicleResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (vehicle_required, vehicle_in_use)")
    @PutMapping("/vehicle")
    public VehicleResponse updateVehicle(@Valid @RequestBody VehicleRequest request) {
        return accountService.updateVehicle(request);
    }

    @Operation(summary = "Посмотреть свой автомобиль",
            description = "Для текущего пользователя. 200 VehicleResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/vehicle")
    public VehicleResponse getVehicle() {
        return accountService.getCurrentVehicle();
    }

    @Operation(summary = "Добавить автомобиль и стать водителем",
            description = "Вошедший клиент с телефоном. VehicleRequest. 201 VehicleResponse. добавляется DRIVER.")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (vehicle_already_exists, phone_required)")
    @PostMapping("/vehicle")
    @ApiResponse(responseCode = "201", description = "Автомобиль добавлен", useReturnTypeSchema = true)
    public ResponseEntity<VehicleResponse> addVehicle(
            @Valid @RequestBody VehicleRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(accountService.addVehicle(request, httpRequest, httpResponse));
    }
}
