package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.exception.ApiException;
import org.springframework.http.HttpStatus;

public enum MyScope {
    ACTIVE,
    HISTORY;

    public static MyScope parse(String value) {
        if (value == null) {
            return null;
        }
        return switch (value) {
            case "active" -> ACTIVE;
            case "history" -> HISTORY;
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        };
    }
}
