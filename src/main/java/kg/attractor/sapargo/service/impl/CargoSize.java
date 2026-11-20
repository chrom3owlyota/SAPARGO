package kg.attractor.sapargo.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

final class CargoSize {
    static final BigDecimal MIN = new BigDecimal("0.01");
    static final BigDecimal MAX = new BigDecimal("30");

    private CargoSize() {
    }

    static Map<String, String> errors(BigDecimal length, BigDecimal width, BigDecimal height, String text) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (length == null && width == null && height == null) {
            if (text == null || text.isBlank()) {
                errors.put("lengthM", "required");
                errors.put("widthM", "required");
                errors.put("heightM", "required");
            }
            return errors;
        }
        check("lengthM", length, errors);
        check("widthM", width, errors);
        check("heightM", height, errors);
        return errors;
    }

    static boolean given(BigDecimal length, BigDecimal width, BigDecimal height) {
        return length != null && width != null && height != null;
    }

    static BigDecimal scale(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.UNNECESSARY);
    }

    static String label(BigDecimal length, BigDecimal width, BigDecimal height) {
        return plain(length) + " × " + plain(width) + " × " + plain(height) + " м";
    }

    private static void check(String field, BigDecimal value, Map<String, String> errors) {
        if (value == null) errors.put(field, "required");
        else if (value.compareTo(MIN) < 0 || value.compareTo(MAX) > 0) errors.put(field, "out_of_range");
        else if (value.stripTrailingZeros().scale() > 2) errors.put(field, "invalid_precision");
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }
}