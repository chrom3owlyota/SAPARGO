package kg.attractor.sapargo.exception;

import kg.attractor.sapargo.dto.RestrictionResponse;
import org.springframework.http.HttpStatus;

import java.util.Map;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final Map<String, String> fieldErrors;
    private final RestrictionResponse restriction;

    public ApiException(HttpStatus status, String code) {
        this(status, code, Map.of());
    }

    public ApiException(HttpStatus status, String code, Map<String, String> fieldErrors) {
        this(status, code, fieldErrors, null);
    }

    public ApiException(HttpStatus status, String code, RestrictionResponse restriction) {
        this(status, code, Map.of(), restriction);
    }

    private ApiException(HttpStatus status, String code, Map<String, String> fieldErrors,
                         RestrictionResponse restriction) {
        super(code);
        this.status = status;
        this.code = code;
        this.fieldErrors = fieldErrors == null ? Map.of() : Map.copyOf(fieldErrors);
        this.restriction = restriction;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }

    public RestrictionResponse getRestriction() {
        return restriction;
    }
}
