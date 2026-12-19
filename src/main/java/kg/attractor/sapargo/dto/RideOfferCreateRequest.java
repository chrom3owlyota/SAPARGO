package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.validation.PriceRules;
import kg.attractor.sapargo.validation.PricedRequest;

import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record RideOfferCreateRequest(
        BigDecimal price,

        @Size(max = 1000)
        String comment
) implements PricedRequest {
    @Override
    public void checkPrices(PriceRules prices) {
        prices.check("price", price, false, PriceRules.PASSENGER_OR_PARCEL);
    }
}
