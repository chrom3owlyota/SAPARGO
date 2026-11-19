package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.AccountService;
import kg.attractor.sapargo.service.PasswordResetService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.security.SessionVersionFilter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Мой профиль")
@RestController
@RequestMapping("/api/account")
public class AccountController {
    private final AccountService accountService;
    private final PasswordResetService passwordResetService;
    private final UserService userService;

    public AccountController(AccountService accountService, PasswordResetService passwordResetService,
                             UserService userService) {
        this.accountService = accountService;
        this.passwordResetService = passwordResetService;
        this.userService = userService;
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

    @Operation(summary = "Изменить пароль своего аккаунта",
            description = "Введите текущий пароль, новый пароль и подтверждение. При успехе текущая сессия сохраняется, остальные сессии и прежние ссылки восстановления теряют силу.")
    @ApiResponse(responseCode = "400", description = "Неверный текущий пароль, неподходящий новый пароль или несовпадение подтверждения")
    @PostMapping("/password")
    @ApiResponse(responseCode = "204", description = "Пароль изменён; текущая сессия сохранена, остальные сессии и прежние ссылки завершены")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody PasswordChangeRequest request,
                                             HttpServletRequest httpRequest) {
        int sessionVersion = accountService.changePassword(request);
        var session = httpRequest.getSession(false);
        if (session != null) {
            httpRequest.changeSessionId();
            session.setAttribute(SessionVersionFilter.SESSION_VERSION, sessionVersion);
        }
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Запросить восстановление из профиля",
            description = "Письмо запрашивается для email текущего аккаунта. Тело запроса отсутствует.")
    @ApiResponse(responseCode = "429", description = "Превышена частота запросов (too_many_requests)")
    @PostMapping("/password-reset")
    @ApiResponse(responseCode = "204", description = "Ссылка восстановления запрошена на email текущего аккаунта")
    public ResponseEntity<Void> requestOwnPasswordReset() {
        passwordResetService.requestReset(userService.getCurrentUser().getEmail());
        return ResponseEntity.noContent().build();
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
