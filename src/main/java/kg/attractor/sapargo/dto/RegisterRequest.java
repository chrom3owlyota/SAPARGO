package kg.attractor.sapargo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 64) String password,
        @NotBlank @Size(min = 8, max = 64) String passwordConfirmation,
        @NotBlank @Pattern(regexp = "ru|ky", message = "invalid") String language,
        @Pattern(regexp = "^\\+[1-9]\\d{7,14}$", message = "invalid") String phone,
        @Valid VehicleRequest vehicle
) {}
