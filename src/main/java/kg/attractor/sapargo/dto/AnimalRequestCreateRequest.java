package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.validation.PriceRules;
import kg.attractor.sapargo.validation.PricedRequest;

import kg.attractor.sapargo.models.enums.ContactMethod;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record AnimalRequestCreateRequest(
        @NotNull @Valid LocationRequest from,
        @NotNull @Valid LocationRequest to,
        @NotNull @Future @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE) OffsetDateTime departureAt,
        @NotBlank @Size(max = 30) String animalType,
        @NotNull @Digits(integer = 5, fraction = 0) @Min(1) @Max(AnimalCountRequest.MAX_COUNT) BigDecimal animalCount,
        @NotNull String vehicleType,
        BigDecimal budget,
        @Size(max = 1000) String comment,
        @Valid AnimalRecipientRequest recipient,
        ContactMethod contactMethod,
        @Size(max = 100) String telegramContact,
        @Size(max = 30) String serviceCategory,
        Boolean priceNegotiable
) implements PricedRequest {
    @Override
    public void checkPrices(PriceRules prices) {
        prices.check("budget", budget, Boolean.TRUE.equals(priceNegotiable), PriceRules.FREIGHT);
    }

    public AnimalRequestCreateRequest(LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
            String animalType, BigDecimal animalCount, String vehicleType, BigDecimal budget, String comment,
            AnimalRecipientRequest recipient) {
        this(from, to, departureAt, animalType, animalCount, vehicleType, budget, comment, recipient, null, null, null, false);
    }

    public AnimalRequestCreateRequest(LocationRequest from, LocationRequest to, OffsetDateTime departureAt,
                                      String animalType, BigDecimal animalCount, String vehicleType,
                                      BigDecimal budget, String comment) {
        this(from, to, departureAt, animalType, animalCount, vehicleType, budget, comment, null);
    }
}
