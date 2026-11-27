package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.ItemSize;
import kg.attractor.sapargo.models.ItemDimensions;
import kg.attractor.sapargo.exception.ApiException;
import org.springframework.http.HttpStatus;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ItemSizes {
    private ItemSizes() {}

    public static boolean hasValues(ItemSize size) {
        return size != null && (size.lengthCm() != null || size.widthCm() != null || size.heightCm() != null);
    }

    public static ItemDimensions read(ItemSize size) {
        if (size == null || (size.lengthCm() == null && size.widthCm() == null && size.heightCm() == null)) return null;
        Map<String, String> errors = new LinkedHashMap<>();
        check("lengthCm", size.lengthCm(), errors);
        check("widthCm", size.widthCm(), errors);
        check("heightCm", size.heightCm(), errors);
        if (!errors.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", errors);
        return new ItemDimensions(size.lengthCm().setScale(2), size.widthCm().setScale(2), size.heightCm().setScale(2));
    }

    public static ItemSize view(ItemDimensions size) {
        return size == null || size.getLengthCm() == null ? null
                : new ItemSize(size.getLengthCm(), size.getWidthCm(), size.getHeightCm());
    }

    public static String label(ItemDimensions size) {
        return size == null ? null : plain(size.getLengthCm()) + " × " + plain(size.getWidthCm()) + " × "
                + plain(size.getHeightCm()) + " см";
    }

    private static void check(String field, BigDecimal value, Map<String, String> errors) {
        if (value == null) errors.put("size." + field, "required");
        else if (value.signum() <= 0 || value.compareTo(new BigDecimal("999999.99")) > 0)
            errors.put("size." + field, "out_of_range");
        else if (value.stripTrailingZeros().scale() > 2) errors.put("size." + field, "invalid_precision");
    }
    private static String plain(BigDecimal value) { return value.stripTrailingZeros().toPlainString(); }
}
