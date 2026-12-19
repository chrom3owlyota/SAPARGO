package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.validation.PriceRules;
import kg.attractor.sapargo.validation.PricedRequest;

import java.math.BigDecimal;

public record ConfirmSeatRequest(BigDecimal agreedPrice) implements PricedRequest {
    @Override
    public void checkPrices(PriceRules prices) {
        if (agreedPrice != null) prices.check("agreedPrice", agreedPrice, false, PriceRules.PASSENGER_OR_PARCEL);
    }
}
