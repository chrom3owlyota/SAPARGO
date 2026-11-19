package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import kg.attractor.sapargo.validation.AccountRules;

@Schema(description = "Замените текущий пароль своим. Новый пароль и подтверждение должны совпадать.", example = """
        {"currentPassword": "CurrentDemo2026!", "password": "NewDemo2026!", "passwordConfirmation": "NewDemo2026!"}
        """)
public record PasswordChangeRequest(
        @NotEmpty String currentPassword,
        @Schema(minLength = AccountRules.PASSWORD_MIN_LENGTH, maxLength = AccountRules.PASSWORD_MAX_LENGTH)
        @NotBlank String password,
        @Schema(minLength = AccountRules.PASSWORD_MIN_LENGTH, maxLength = AccountRules.PASSWORD_MAX_LENGTH)
        @NotBlank String passwordConfirmation
) {}
