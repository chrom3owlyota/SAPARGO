package kg.attractor.sapargo.validation;

import kg.attractor.sapargo.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Rules for submitted amounts only. Stored amounts may predate these limits. */
public final class PriceRules {
    public static final int PASSENGER_OR_PARCEL = 20_000;
    public static final int FREIGHT = 300_000;

    private final Map<String, String> errors = new LinkedHashMap<>();

    public void check(String field, BigDecimal value, boolean negotiable, int limit) {
        if (negotiable) {
            if (value != null) errors.put(field, "invalid");
        } else if (value == null) {
            errors.put(field, "required");
        } else if (value.signum() <= 0 || value.compareTo(BigDecimal.valueOf(limit)) > 0) {
            errors.put(field, "out_of_range");
        } else if (value.stripTrailingZeros().scale() > 0) {
            errors.put(field, "invalid_precision");
        }
    }

    public Map<String, String> errors() {
        return Map.copyOf(errors);
    }

    public static BigDecimal agreedPrice(BigDecimal value, int limit) {
        var prices = new PriceRules();
        prices.check("agreedPrice", value, false, limit);
        prices.requireValid();
        // check() reports a missing price, so requireValid() has already thrown for null.
        return Objects.requireNonNull(value).setScale(2);
    }

    public void requireValid() {
        if (!errors.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", errors());
    }
}
