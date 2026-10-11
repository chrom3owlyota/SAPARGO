package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LanguageUpdateRequest(
        @NotBlank @Pattern(regexp = "ru|ky") String language
) {}
