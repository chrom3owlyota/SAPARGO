package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Schema(description = "Поддерживаемые языки интерфейса: ru и ky.", example = """
        {"language": "ky"}
        """)
public record LanguageUpdateRequest(
        @NotBlank @Pattern(regexp = "ru|ky|en") String language
) {}
