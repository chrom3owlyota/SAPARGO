package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;
import kg.attractor.sapargo.validation.AccountRules;

@Schema(description = "Подставьте токен из письма и дважды укажите новый пароль.", example = """
        {"token": "TOKEN_FROM_EMAIL", "password": "NewDemo2026!", "passwordConfirmation": "NewDemo2026!"}
        """)
public record PasswordResetConfirmRequest(
        @NotBlank @Size(max = 100) String token,
        @Schema(minLength = AccountRules.PASSWORD_MIN_LENGTH, maxLength = AccountRules.PASSWORD_MAX_LENGTH)
        @NotBlank String password,
        @Schema(minLength = AccountRules.PASSWORD_MIN_LENGTH, maxLength = AccountRules.PASSWORD_MAX_LENGTH)
        @NotBlank String passwordConfirmation
) {}
