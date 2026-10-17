package kg.attractor.sapargo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import kg.attractor.sapargo.models.enums.ContactMethod;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record RideRequestCreateRequest(
        @NotNull @Valid LocationRequest from,
        @NotNull @Valid LocationRequest to,
        @NotNull @Future OffsetDateTime departureAt,
        @NotNull @Min(1) @Max(8) Integer passengers,
        @NotNull Boolean baggage,
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal desiredPrice,
        @Size(max = 1000) String comment,
        @NotNull ContactMethod contactMethod
) {}
