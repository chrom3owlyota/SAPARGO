package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Подставьте токен из ссылки восстановления.", example = """
        {"token": "TOKEN_FROM_EMAIL"}
        """)
public record PasswordResetCheckRequest(
        @NotBlank @Size(max = 100) String token
) {}