package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.PasswordResetCheckRequest;
import kg.attractor.sapargo.dto.PasswordResetConfirmRequest;
import kg.attractor.sapargo.dto.PasswordResetRequest;
import kg.attractor.sapargo.service.PasswordResetService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Авторизация")
@RestController
@RequestMapping("/api/auth/password-reset")
public class PasswordResetController {
    private final PasswordResetService passwordResetService;

    public PasswordResetController(PasswordResetService passwordResetService) {
        this.passwordResetService = passwordResetService;
    }

    @Operation(summary = "Запросить письмо для восстановления пароля",
            description = "Для корректного адреса ответ одинаков независимо от существования аккаунта. Если восстановление доступно, на почту отправляется ссылка.")
    @ApiResponse(responseCode = "429", description = "Слишком много запросов (too_many_requests)")
    @PostMapping
    @ApiResponse(responseCode = "204", description = "Запрос обработан")
    public ResponseEntity<Void> request(@Valid @RequestBody PasswordResetRequest request) {
        passwordResetService.requestReset(request.email());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Проверить токен восстановления",
            description = "Проверяет переданный токен. Ссылку можно использовать для смены пароля после успешной проверки.")
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (reset_link_invalid, reset_link_used, reset_link_expired)")
    @PostMapping("/check")
    @ApiResponse(responseCode = "204", description = "Токен действителен")
    public ResponseEntity<Void> check(@Valid @RequestBody PasswordResetCheckRequest request) {
        passwordResetService.checkToken(request.token());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Установить новый пароль по токену",
            description = "Пароль и подтверждение должны совпадать. После успешного изменения токен использовать повторно нельзя.")
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (reset_link_invalid, reset_link_used, reset_link_expired, password_mismatch, validation_failed)")
    @PostMapping("/confirm")
    @ApiResponse(responseCode = "204", description = "Пароль изменён")
    public ResponseEntity<Void> confirm(@Valid @RequestBody PasswordResetConfirmRequest request) {
        passwordResetService.resetPassword(request);
        return ResponseEntity.noContent().build();
    }
}