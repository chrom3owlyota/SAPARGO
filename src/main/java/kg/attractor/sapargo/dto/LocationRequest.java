package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Место из поиска карты. Для запроса подставьте действующий ключ из /api/maps/places.",
        example = """
                {"label": "Бишкек","latitude": 42.8746,"longitude": 74.5698,"localityKey": "example:b:g","localityName": "Бишкек"}
                """)
public record LocationRequest(
        @NotBlank
        @Size(max = 255)
        String label,

        @jakarta.validation.constraints.NotNull
        @DecimalMin("-90.0")
        @DecimalMax("90.0")
        BigDecimal latitude,

        @jakarta.validation.constraints.NotNull
        @DecimalMin("-180.0")
        @DecimalMax("180.0")
        BigDecimal longitude,

        @NotBlank
        @Size(max = 100)
        String localityKey,

        @NotBlank
        @Size(max = 100)
        String localityName
) {
}
