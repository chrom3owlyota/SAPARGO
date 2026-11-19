package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Запрос ссылки восстановления на почту",
        example = """
                {"email": "aidana@example.test"}
                """)
public record PasswordResetRequest(
        @NotBlank @Email @Size(max = 254) String email
) {}