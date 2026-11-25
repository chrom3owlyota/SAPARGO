package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.VehicleType;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import kg.attractor.sapargo.models.enums.ContactMethod;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record RideRequestCreateRequest(
        @NotNull @Valid LocationRequest from,
        @NotNull @Valid LocationRequest to,
        @NotNull @Future
        @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
        OffsetDateTime departureAt,
        @NotNull @Min(1) @Max(8) Integer passengers,
        @NotNull Boolean baggage,
        @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal desiredPrice,
        @Size(max = 1000) String comment,
        @NotNull ContactMethod contactMethod,
        @Size(max = 100) String telegramContact,
        VehicleType vehicleType
) {
    public RideRequestCreateRequest(LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
            Integer passengers, Boolean baggage, BigDecimal desiredPrice, String comment,
            ContactMethod contactMethod, String telegramContact) {
        this(from, to, departureAt, passengers, baggage, desiredPrice, comment, contactMethod, telegramContact, null);
    }
}
