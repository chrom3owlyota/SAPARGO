package kg.attractor.sapargo.validation;

import kg.attractor.sapargo.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Existing account policy, shared by registration, change and recovery. */
public final class AccountRules {
    public static final int NAME_MIN_LENGTH = 1;
    public static final int NAME_MAX_LENGTH = 100;
    public static final int PASSWORD_MIN_LENGTH = 8;
    public static final int PASSWORD_MAX_LENGTH = 64;
    public static final int PASSWORD_MAX_UTF8_BYTES = 72;
    private static final Pattern EDGE_WHITESPACE = Pattern.compile(
            "^[\\x00-\\x20\\p{Z}\\uFEFF]+|[\\x00-\\x20\\p{Z}\\uFEFF]+$");
    private static final Pattern PASSWORD_WHITESPACE = Pattern.compile("[\\s\\p{Z}\\u001c-\\u001f\\uFEFF]");

    private AccountRules() {}

    public static String normalizeName(String value) {
        return value == null ? null : EDGE_WHITESPACE.matcher(value).replaceAll("");
    }

    public static void validatePassword(String password, String confirmation) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (password == null || normalizeName(password).isEmpty()) {
            errors.put("password", "required");
        } else if (PASSWORD_WHITESPACE.matcher(password).find()) {
            errors.put("password", "password_whitespace");
        } else if (password.length() < PASSWORD_MIN_LENGTH || password.length() > PASSWORD_MAX_LENGTH
                || password.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_UTF8_BYTES) {
            errors.put("password", "invalid_length");
        }
        if (confirmation == null || normalizeName(confirmation).isEmpty()) {
            errors.put("passwordConfirmation", "required");
        } else if (!confirmation.equals(password)) {
            errors.put("passwordConfirmation", "password_mismatch");
        }
        if (!errors.isEmpty()) {
            String code = errors.size() == 1 && errors.containsValue("password_mismatch")
                    ? "password_mismatch" : "validation_failed";
            throw new ApiException(HttpStatus.BAD_REQUEST, code, errors);
        }
    }
}
