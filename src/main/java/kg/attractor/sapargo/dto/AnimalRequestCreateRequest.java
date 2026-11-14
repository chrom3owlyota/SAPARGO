package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import kg.attractor.sapargo.models.enums.VehicleType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record AnimalRequestCreateRequest(
        @NotNull @Valid LocationRequest from,
        @NotNull @Valid LocationRequest to,
        @NotNull @Future @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE) OffsetDateTime departureAt,
        @NotBlank @Size(max = 30) String animalType,
        @NotNull @Digits(integer = 10, fraction = 0) @DecimalMin("1") @DecimalMax("2147483647") BigDecimal animalCount,
        @NotNull VehicleType vehicleType,
        @NotNull @Digits(integer = 10, fraction = 2) @DecimalMin(value = "0.00") BigDecimal budget,
        @Size(max = 1000) String comment,
        @Valid AnimalRecipientRequest recipient
) {
    public AnimalRequestCreateRequest(LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
                                      String animalType, BigDecimal animalCount, VehicleType vehicleType,
                                      BigDecimal budget, String comment) {
        this(from, to, departureAt, animalType, animalCount, vehicleType, budget, comment, null);
    }
}
