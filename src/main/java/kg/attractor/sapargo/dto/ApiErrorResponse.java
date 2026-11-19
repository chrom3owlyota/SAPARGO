package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

@Schema(description = "Ошибка API. Клиент обрабатывает code и причины ошибок отдельных полей.")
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
