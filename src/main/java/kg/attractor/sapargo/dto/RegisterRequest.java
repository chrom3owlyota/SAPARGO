package kg.attractor.sapargo.dto;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.media.Schema;
import kg.attractor.sapargo.models.enums.PhoneCountry;
import kg.attractor.sapargo.validation.AccountRules;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Новый аккаунт. Автомобиль и телефон можно указать при регистрации.",
        example = """
                {"name": "Айдана","email": "aidana@example.test","password": "DemoPass2026!","passwordConfirmation": "DemoPass2026!","language": "ru"}
                """)
public record RegisterRequest(
        @NotBlank @Size(max = AccountRules.NAME_MAX_LENGTH) String name,
        @NotBlank @Email @Size(max = 254) String email,
        @Schema(minLength = AccountRules.PASSWORD_MIN_LENGTH, maxLength = AccountRules.PASSWORD_MAX_LENGTH)
        @NotBlank String password,
        @Schema(minLength = AccountRules.PASSWORD_MIN_LENGTH, maxLength = AccountRules.PASSWORD_MAX_LENGTH)
        @NotBlank String passwordConfirmation,
        @NotBlank @Pattern(regexp = "ru|ky|en", message = "invalid") String language,
        @Size(max = 64) String phone,
        @Valid VehicleRequest vehicle,
        @Schema(implementation = PhoneCountry.class, description = "Страна телефона из GET /api/phone-countries")
        @Size(max = 2) String phoneCountry
) {
    public RegisterRequest {
        name = AccountRules.normalizeName(name);
    }
}
