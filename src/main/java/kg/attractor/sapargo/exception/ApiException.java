package kg.attractor.sapargo.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.Map;

@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final Map<String, String> fields;

    public ApiException(HttpStatus status, String code) {
        this(status, code, Map.of());
    }

    public ApiException(
            HttpStatus status,
            String code,
            Map<String, String> fields
    ) {
        super(code);
        this.status = status;
        this.code = code;
        this.fields = Map.copyOf(fields);
    }

}