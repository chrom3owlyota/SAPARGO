package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record ParcelOfferCreateRequest(
        @NotNull
        @DecimalMin("0.00")
        @DecimalMax("9999999999.99")
        @Digits(integer = 10, fraction = 2)
        BigDecimal price,

        @NotNull
        OffsetDateTime pickupAt,

        @Size(max = 1000)
        String comment
) {
}
