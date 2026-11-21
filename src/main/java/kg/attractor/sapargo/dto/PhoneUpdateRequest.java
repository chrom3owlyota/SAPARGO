package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;
import kg.attractor.sapargo.models.enums.PhoneCountry;

@Schema(description = "Национальный номер и страна из телефонного справочника.", example = """
        {"phone": "700123456", "phoneCountry": "KG"}
        """)
public record PhoneUpdateRequest(
        @NotBlank @Size(max = 64) String phone,
        @Schema(implementation = PhoneCountry.class, description = "ISO страны из GET /api/phone-countries; обязателен для национального номера", example = "KG")
        @Size(max = 2) String phoneCountry
) {}
