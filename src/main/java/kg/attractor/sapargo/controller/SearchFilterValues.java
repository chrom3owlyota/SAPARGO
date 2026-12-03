package kg.attractor.sapargo.controller;

import java.math.BigDecimal;
import kg.attractor.sapargo.exception.ApiException;
import org.springframework.http.HttpStatus;

final class SearchFilterValues {
    private SearchFilterValues() {}

    static Integer minSeats(String value) {
        if (value == null) return null;
        try {
            if (!value.matches("[0-9]+")) throw invalid();
            int parsed = Integer.parseInt(value);
            if (parsed < 1) throw invalid();
            return parsed;
        } catch (NumberFormatException exception) {
            throw invalid();
        }
    }

    static BigDecimal maxPrice(String value) {
        if (value == null) return null;
        if (!value.matches("[0-9]{1,10}(?:\\.[0-9]{1,2})?")) throw invalid();
        return new BigDecimal(value);
    }

    static String code(String value) {
        if (value == null) return null;
        if (!value.matches("[A-Z][A-Z0-9_]{1,29}")) throw invalid();
        return value;
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
    }
}
