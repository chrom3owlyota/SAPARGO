package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.validation.PriceRules;
import kg.attractor.sapargo.validation.PricedRequest;

import java.math.BigDecimal;

public record PriceRequest(
        BigDecimal price
) implements PricedRequest {
    @Override
    public void checkPrices(PriceRules prices) {
        prices.check("price", price, false, PriceRules.PASSENGER_OR_PARCEL);
    }
}