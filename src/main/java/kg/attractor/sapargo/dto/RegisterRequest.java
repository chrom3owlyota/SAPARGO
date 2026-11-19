package kg.attractor.sapargo.dto;

import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.media.Schema;
import kg.attractor.sapargo.models.enums.PhoneCountry;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Новый аккаунт. Автомобиль и телефон можно указать при регистрации.",
        example = """
                {"name": "Айдана","email": "aidana@example.test","password": "DemoPass2026!","passwordConfirmation": "DemoPass2026!","language": "ru"}
                """)
public record RegisterRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 64) String password,
        @NotBlank @Size(min = 8, max = 64) String passwordConfirmation,
        @NotBlank @Pattern(regexp = "ru|ky", message = "invalid") String language,
        @Size(max = 64) String phone,
        @Valid VehicleRequest vehicle,
        @Schema(implementation = PhoneCountry.class, description = "Страна телефона из GET /api/phone-countries")
        @Size(max = 2) String phoneCountry
) {}
