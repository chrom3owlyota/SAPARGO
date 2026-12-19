package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.validation.PriceRules;
import kg.attractor.sapargo.validation.PricedRequest;

import kg.attractor.sapargo.models.enums.ContactMethod;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Digits;
import io.swagger.v3.oas.annotations.media.Schema;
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
        @Max(Integer.MAX_VALUE)
        @Digits(integer = 10, fraction = 0)
        @Schema(implementation = Integer.class)
        BigDecimal offeredSeats,

        boolean allowsParcels,

        boolean allowsBaggage,

        @Size(max = 1000)
        String comment,

        BigDecimal pricePerPassenger,

        Boolean allowsPickupAtAddress,

        @Size(max = 200)
        String pickupArea,

        Boolean allowsSmallCargo,

        Boolean allowsAnimals,
        ContactMethod contactMethod,
        @Size(max = 100) String telegramContact,
        BigDecimal parcelPrice,
        Boolean priceNegotiable,
        Boolean parcelPriceNegotiable
) implements PricedRequest {
    @Override
    public void checkPrices(PriceRules prices) {
        if ((offeredSeats != null && offeredSeats.signum() > 0) || pricePerPassenger != null) {
            prices.check("pricePerPassenger", pricePerPassenger, Boolean.TRUE.equals(priceNegotiable), PriceRules.PASSENGER_OR_PARCEL);
        }
        if (allowsParcels || parcelPrice != null) {
            prices.check("parcelPrice", parcelPrice, Boolean.TRUE.equals(parcelPriceNegotiable), PriceRules.PASSENGER_OR_PARCEL);
        }
    }

    public TripCreateRequest(UUID vehicleId, LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
            BigDecimal offeredSeats, boolean allowsParcels, boolean allowsBaggage, String comment,
            BigDecimal pricePerPassenger, Boolean allowsPickupAtAddress, String pickupArea,
            Boolean allowsSmallCargo, Boolean allowsAnimals, ContactMethod contactMethod, String telegramContact) {
        this(vehicleId, from, to, departureAt, offeredSeats, allowsParcels, allowsBaggage, comment,
                pricePerPassenger, allowsPickupAtAddress, pickupArea, allowsSmallCargo, allowsAnimals,
                contactMethod, telegramContact, null, false, allowsParcels);
    }
    public TripCreateRequest(UUID vehicleId, LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
            BigDecimal offeredSeats, boolean allowsParcels, boolean allowsBaggage, String comment,
            BigDecimal pricePerPassenger, Boolean allowsPickupAtAddress, String pickupArea,
            Boolean allowsSmallCargo, Boolean allowsAnimals) {
        this(vehicleId, from, to, departureAt, offeredSeats, allowsParcels, allowsBaggage, comment,
                pricePerPassenger, allowsPickupAtAddress, pickupArea, allowsSmallCargo, allowsAnimals, null, null);
    }

        public TripCreateRequest {
                allowsAnimals = Boolean.TRUE.equals(allowsAnimals);
        }

        public TripCreateRequest(UUID vehicleId, LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
                                 int offeredSeats, boolean allowsParcels, boolean allowsBaggage, String comment,
                                 BigDecimal pricePerPassenger, Boolean allowsPickupAtAddress, String pickupArea,
                                 Boolean allowsSmallCargo) {
                this(vehicleId, from, to, departureAt, BigDecimal.valueOf(offeredSeats), allowsParcels, allowsBaggage, comment,
                        pricePerPassenger, allowsPickupAtAddress, pickupArea, allowsSmallCargo, false);
        }

        public TripCreateRequest(UUID vehicleId, LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
                                 int offeredSeats, boolean allowsParcels, boolean allowsBaggage, String comment,
                                 BigDecimal pricePerPassenger) {
                this(vehicleId, from, to, departureAt, BigDecimal.valueOf(offeredSeats), allowsParcels, allowsBaggage, comment,
                        pricePerPassenger, false, null, false, false);
        }
}