package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.validation.PriceRules;
import kg.attractor.sapargo.validation.PricedRequest;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record ParcelOfferCreateRequest(
        BigDecimal price,

        @NotNull
        OffsetDateTime pickupAt,

        @Size(max = 1000)
        String comment
) implements PricedRequest {
    @Override
    public void checkPrices(PriceRules prices) {
        prices.check("price", price, false, PriceRules.PASSENGER_OR_PARCEL);
    }
}
