package kg.attractor.sapargo.validation;

import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.util.Map;
import java.util.regex.Pattern;

public final class TelegramContacts {
    private static final Pattern CONTACT = Pattern.compile(
            "(?:(?:https://)?t\\.me/|@)?([A-Za-z][A-Za-z0-9_]{4,31})|(?:(?:https://)?t\\.me/)?(\\+[1-9][0-9]{6,14})");

    private TelegramContacts() {}

    public static String forMethod(ContactMethod method, String value) {
        return method == ContactMethod.TELEGRAM ? normalize(value) : null;
    }

    public static String normalize(String value) {
        var match = CONTACT.matcher(value == null ? "" : value.trim());
        if (!match.matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("telegramContact", "invalid"));
        }
        return match.group(1) == null ? match.group(2) : "@" + match.group(1);
    }
}
