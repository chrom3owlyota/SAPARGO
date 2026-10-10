package kg.attractor.sapargo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kg.attractor.sapargo.models.enums.VehicleType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record CargoRequestCreateRequest(

        @NotNull
        @Valid
        LocationRequest from,

        @NotNull
        @Valid
        LocationRequest to,

        @NotNull
        @Future
        OffsetDateTime departureAt,

        @NotBlank
        @Size(max = 200)
        String cargoType,

        @NotNull
        VehicleType vehicleType,

        @NotNull
        @jakarta.validation.constraints.Digits(integer = 9, fraction = 3)
        @DecimalMin(value = "0.001")
        BigDecimal weightKg,

        @NotBlank
        @Size(max = 1000)
        String dimensions,

        @NotNull
        @jakarta.validation.constraints.Digits(integer = 10, fraction = 2)
        @DecimalMin(value = "0.00")
        BigDecimal budget,

        @Size(max = 1000)
        String comment
) {
}
