package kg.attractor.sapargo.validation;

import kg.attractor.sapargo.config.LicensePlateProperties;
import kg.attractor.sapargo.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class LicensePlates {
    public enum Format { STANDARD, LEGAL_ENTITY, LEGACY }

    private static final Pattern STANDARD = Pattern.compile("(\\d{2})(\\d{3})([A-Z]{3})");
    private static final Pattern LEGAL_ENTITY = Pattern.compile("(\\d{2})(\\d{3})([A-Z]{2})");
    private static final Pattern LEGACY = Pattern.compile("([A-Z])(\\d{4})([A-Z]{2})");
    private static final String CYRILLIC = "АВЕКМНОРСТУХ";
    private static final String LATIN = "ABEKMHOPCTYX";

    private final Set<String> regions;
    private final Set<String> legacyRegions;

    public LicensePlates(LicensePlateProperties properties) {
        this.regions = Set.copyOf(properties.regions());
        this.legacyRegions = Set.copyOf(properties.legacyRegions());
    }

    public static String normalize(String value) {
        if (value == null) return null;
        String upper = value.toUpperCase(Locale.ROOT);
        StringBuilder result = new StringBuilder(upper.length());
        for (char symbol : upper.toCharArray()) {
            if (Character.isWhitespace(symbol) || symbol == '-' || symbol == '.') continue;
            int cyrillic = CYRILLIC.indexOf(symbol);
            result.append(cyrillic >= 0 ? LATIN.charAt(cyrillic) : symbol);
        }
        return result.toString();
    }

    public String validate(String value, String field) {
        String plate = normalize(value);
        if (plate == null || plate.isEmpty()) throw invalid(field, "required");
        Format format = format(plate);
        if (format == null) throw invalid(field, "license_plate_format");
        if (!knownRegion(plate, format)) throw invalid(field, "license_plate_region");
        return plate;
    }

    public static Format format(String plate) {
        if (STANDARD.matcher(plate).matches()) return Format.STANDARD;
        if (LEGAL_ENTITY.matcher(plate).matches()) return Format.LEGAL_ENTITY;
        if (LEGACY.matcher(plate).matches()) return Format.LEGACY;
        return null;
    }

    private boolean knownRegion(String plate, Format format) {
        return format == Format.LEGACY
                ? legacyRegions.contains(plate.substring(0, 1))
                : regions.contains(plate.substring(0, 2));
    }

    private static ApiException invalid(String field, String error) {
        return new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of(field, error));
    }
}
