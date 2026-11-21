package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AccountResponse;
import kg.attractor.sapargo.dto.RegisterRequest;
import kg.attractor.sapargo.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Авторизация")
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "Зарегистрироваться и начать сессию",
            description = "Доступно без входа. RegisterRequest. 201 AccountResponse, сразу авторизован.")
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed, password_mismatch)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (email_taken)")
    @PostMapping("/register")
    @ApiResponse(responseCode = "201", description = "Аккаунт создан, сессия открыта", useReturnTypeSchema = true)
    public ResponseEntity<AccountResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.register(request, httpRequest, httpResponse));
    }
}
