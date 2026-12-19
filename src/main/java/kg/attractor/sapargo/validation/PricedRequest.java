package kg.attractor.sapargo.validation;

/** Validate the amount and its mode together, including on PUT. */
@ValidPrices
public interface PricedRequest {
    void checkPrices(PriceRules prices);

    default void requireValidPrices() {
        var prices = new PriceRules();
        checkPrices(prices);
        prices.requireValid();
    }
}
