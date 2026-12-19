package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.validation.PriceRules;
import kg.attractor.sapargo.validation.PricedRequest;

import kg.attractor.sapargo.models.enums.ContactMethod;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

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
        @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
        OffsetDateTime departureAt,

        @NotBlank
        @Size(max = 200)
        String cargoType,

        @NotNull
        String vehicleType,

        @NotNull
        @jakarta.validation.constraints.Digits(integer = 9, fraction = 3)
        @DecimalMin(value = "0.001")
        BigDecimal weightKg,

        @Size(max = 1000)
        String dimensions,

        BigDecimal budget,

        @Size(max = 1000)
        String comment,

        @Min(0)
        @Max(3)
        Integer loaders,
        ContactMethod contactMethod,
        @Size(max = 100) String telegramContact,
        BigDecimal lengthM,
        BigDecimal widthM,
        BigDecimal heightM,
        ItemSize size, Boolean sizeChanged, @jakarta.validation.Valid AnimalRecipientRequest recipient,
        @Size(max = 30) String serviceCategory,
        Boolean priceNegotiable
) implements PricedRequest {
    @Override
    public void checkPrices(PriceRules prices) {
        prices.check("budget", budget, Boolean.TRUE.equals(priceNegotiable), PriceRules.FREIGHT);
    }

    public CargoRequestCreateRequest(LocationRequest from, LocationRequest to, OffsetDateTime departureAt, String cargoType, String vehicleType, BigDecimal weightKg, String dimensions, BigDecimal budget, String comment, Integer loaders, ContactMethod contactMethod, String telegramContact, BigDecimal lengthM, BigDecimal widthM, BigDecimal heightM) {
        this(from, to, departureAt, cargoType, vehicleType, weightKg, dimensions, budget, comment, loaders, contactMethod, telegramContact, lengthM, widthM, heightM, null, null, null, null, false);
    }

        public CargoRequestCreateRequest(LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
                                         String cargoType, String vehicleType, BigDecimal weightKg, String dimensions, BigDecimal budget,
                                         String comment, Integer loaders, ContactMethod contactMethod, String telegramContact) {
                this(from, to, departureAt, cargoType, vehicleType, weightKg, dimensions, budget, comment, loaders,
                        contactMethod, telegramContact, null, null, null);
        }

        public CargoRequestCreateRequest(LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
                                         String cargoType, String vehicleType, BigDecimal weightKg, String dimensions, BigDecimal budget,
                                         String comment, Integer loaders) {
                this(from, to, departureAt, cargoType, vehicleType, weightKg, dimensions, budget, comment, loaders, null,
                        null);
        }

        public CargoRequestCreateRequest(LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
                                         String cargoType, String vehicleType, BigDecimal weightKg,
                                         String dimensions, BigDecimal budget, String comment) {
                this(from, to, departureAt, cargoType, vehicleType, weightKg, dimensions, budget, comment, null);
        }
}