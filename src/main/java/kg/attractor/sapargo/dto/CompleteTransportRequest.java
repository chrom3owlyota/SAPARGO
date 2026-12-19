package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.validation.PriceRules;
import kg.attractor.sapargo.validation.PricedRequest;

import java.math.BigDecimal;

public record CompleteTransportRequest(BigDecimal totalPrice) implements PricedRequest {
    @Override
    public void checkPrices(PriceRules prices) {
        if (totalPrice != null) prices.check("totalPrice", totalPrice, false, PriceRules.FREIGHT);
    }
}
