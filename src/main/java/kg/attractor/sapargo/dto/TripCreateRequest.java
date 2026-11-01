package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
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
        UUID vehicleId,

        @NotNull
        @Valid
        LocationRequest from,

        @NotNull
        @Valid
        LocationRequest to,

        @NotNull
        @Future
        @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
        OffsetDateTime departureAt,

        @NotNull
        @Min(0)
        Integer offeredSeats,

        boolean allowsParcels,

        boolean allowsBaggage,

        @Size(max = 1000)
        String comment,

        @jakarta.validation.constraints.Digits(integer = 10, fraction = 2)
        @DecimalMin("0.00")
        BigDecimal pricePerPassenger,

        Boolean allowsPickupAtAddress,

        @Size(max = 200)
        String pickupArea,

        Boolean allowsSmallCargo,

        Boolean allowsAnimals
) {
        public TripCreateRequest {
                allowsAnimals = Boolean.TRUE.equals(allowsAnimals);
        }

        public TripCreateRequest(UUID vehicleId, LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
                                 Integer offeredSeats, boolean allowsParcels, boolean allowsBaggage, String comment,
                                 BigDecimal pricePerPassenger, Boolean allowsPickupAtAddress, String pickupArea,
                                 Boolean allowsSmallCargo) {
                this(vehicleId, from, to, departureAt, offeredSeats, allowsParcels, allowsBaggage, comment,
                        pricePerPassenger, allowsPickupAtAddress, pickupArea, allowsSmallCargo, false);
        }

        public TripCreateRequest(UUID vehicleId, LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
                                 Integer offeredSeats, boolean allowsParcels, boolean allowsBaggage, String comment,
                                 BigDecimal pricePerPassenger) {
                this(vehicleId, from, to, departureAt, offeredSeats, allowsParcels, allowsBaggage, comment,
                        pricePerPassenger, false, null, false, false);
        }
}