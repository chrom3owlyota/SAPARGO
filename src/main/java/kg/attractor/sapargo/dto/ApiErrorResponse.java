package kg.attractor.sapargo.dto;

import java.util.Map;

public record ApiErrorResponse(int status, String code, Map<String, String> fieldErrors) {
    public ApiErrorResponse {
        fieldErrors = fieldErrors == null ? Map.of() : Map.copyOf(fieldErrors);
    }

    public static ApiErrorResponse of(int status, String code) {
        return new ApiErrorResponse(status, code, Map.of());
    }
}
