package kg.attractor.sapargo.validation;

import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.enums.PhoneCountry;
import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.Map;

public final class PhoneNumbers {
    private PhoneNumbers() {}

    public static String normalize(String countryId, String value, boolean optional) {
        PhoneCountry country = null;
        if (countryId != null) {
            try {
                country = PhoneCountry.valueOf(countryId);
            } catch (IllegalArgumentException exception) {
                throw invalid("phoneCountry", "unsupported_phone_country");
            }
        }
        if (optional && value == null) return null;
        if (value == null || value.isBlank()) throw invalid("phone", "required");
        if (value.length() > 64) throw invalid("phone", "invalid_phone");
        String compact = value.replaceAll("[ ()\\-\\t\\r\\n]", "");
        if (compact.matches("0+")) throw invalid("phone", "invalid_phone");
        if (compact.startsWith("00") && (country == null || !country.accepts(compact))) {
            compact = "+" + compact.substring(2);
        }
        if (!compact.matches("\\+?[0-9]+")) throw invalid("phone", "invalid_phone");

        // Compatibility for existing API clients: only an unambiguous, valid full number.
        if (country == null) {
            if (!compact.startsWith("+")) throw invalid("phoneCountry", "phone_country_required");
            final String full = compact;
            var candidates = Arrays.stream(PhoneCountry.values())
                    .filter(c -> full.startsWith(c.callingCode())
                            && c.accepts(full.substring(c.callingCode().length())))
                    .toList();
            if (candidates.size() > 1) throw invalid("phoneCountry", "phone_country_required");
            if (candidates.isEmpty()) throw invalid("phone", "invalid_phone");
            country = candidates.get(0);
        }

        String national = compact;
        if (compact.startsWith("+")) {
            if (!compact.startsWith(country.callingCode())) {
                throw invalid("phone", "phone_country_mismatch");
            }
            national = compact.substring(country.callingCode().length());
        }
        if (!country.accepts(national)) throw invalid("phone", "invalid_phone");
        return country.callingCode() + national;
    }

    private static ApiException invalid(String field, String error) {
        return new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of(field, error));
    }
}
