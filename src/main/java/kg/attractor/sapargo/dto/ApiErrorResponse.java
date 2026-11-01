package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

public record ApiErrorResponse(int status, String code, Map<String, String> fieldErrors,
                               @JsonInclude(JsonInclude.Include.NON_NULL) RestrictionResponse restriction) {
    public ApiErrorResponse {
        fieldErrors = fieldErrors == null ? Map.of() : Map.copyOf(fieldErrors);
    }

    public ApiErrorResponse(int status, String code, Map<String, String> fieldErrors) {
        this(status, code, fieldErrors, null);
    }

    public static ApiErrorResponse of(int status, String code) {
        return new ApiErrorResponse(status, code, Map.of());
    }
}
