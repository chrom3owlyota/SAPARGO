package kg.attractor.sapargo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TripCreateRequest(
        @NotNull
        UUID vehicleId,

        @NotNull
        @Valid
        LocationRequest from,

        @NotNull
        @Valid
        LocationRequest to,

        @NotNull
        @Future
        OffsetDateTime departureAt,

        @Min(1)
        int offeredSeats,

        boolean allowsParcels,

        boolean allowsBaggage,

        @Size(max = 1000)
        String comment,

        @NotNull
        @DecimalMin("0.01")
        BigDecimal pricePerPassenger
) {
}