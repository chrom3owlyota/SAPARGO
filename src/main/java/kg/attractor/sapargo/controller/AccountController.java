package kg.attractor.sapargo.controller;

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

    @GetMapping
    public AccountResponse getAccount() {
        return accountService.getCurrentAccount();
    }

    @PatchMapping("/phone")
    public AccountResponse updatePhone(@Valid @RequestBody PhoneUpdateRequest request) {
        return accountService.updatePhone(request);
    }

    @PatchMapping("/language")
    public AccountResponse updateLanguage(@Valid @RequestBody LanguageUpdateRequest request) {
        return accountService.updateLanguage(request);
    }

    @PatchMapping("/name")
    public AccountResponse updateName(@Valid @RequestBody NameUpdateRequest request) {
        return accountService.updateName(request);
    }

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

    @PostMapping("/password-reset")
    @ApiResponse(responseCode = "204", description = "Ссылка восстановления запрошена на email текущего аккаунта")
    public ResponseEntity<Void> requestOwnPasswordReset() {
        passwordResetService.requestReset(userService.getCurrentUser().getEmail());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/vehicle")
    public VehicleResponse updateVehicle(@Valid @RequestBody VehicleRequest request) {
        return accountService.updateVehicle(request);
    }

    @GetMapping("/vehicle")
    public VehicleResponse getVehicle() {
        return accountService.getCurrentVehicle();
    }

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
