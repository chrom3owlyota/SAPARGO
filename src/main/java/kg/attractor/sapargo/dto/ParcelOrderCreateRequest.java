package kg.attractor.sapargo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kg.attractor.sapargo.models.enums.ParcelCategory;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ParcelOrderCreateRequest(
        @NotNull @Valid LocationRequest from,
        @NotNull @Valid LocationRequest to,
        @NotNull ParcelCategory category,
        @NotBlank @Size(max = 1000) String description,
        @NotNull @Digits(integer = 9, fraction = 3) @DecimalMin("0.001") BigDecimal weightKg,
        @Size(max = 200) String dimensions,
        @NotNull LocalDate date,
        @NotNull @Digits(integer = 10, fraction = 2) @DecimalMin("0.00") BigDecimal budget
) {
}
