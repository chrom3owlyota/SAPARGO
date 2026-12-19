package kg.attractor.sapargo.exception;

import kg.attractor.sapargo.dto.ApiErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.converter.HttpMessageNotReadableException;
import tools.jackson.databind.DatabindException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ApiErrorResponse> handleConcurrentUpdate(OptimisticLockingFailureException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiErrorResponse.of(409, "record_changed"));
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApi(ApiException exception) {
        return ResponseEntity.status(exception.getStatus())
                .body(new ApiErrorResponse(exception.getStatus().value(), exception.getCode(), exception.getFieldErrors(),
                        exception.getRestriction()));
    }

    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        return handleExceptionInternal(
                exception,
                photoTooLargeError(status.value()),
                headers,
                status,
                request
        );
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException exception, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        ClassPathResource page = new ClassPathResource("static/index.html");
        if (request instanceof ServletWebRequest servlet
                && servlet.getRequest().getRequestURI().matches("/[^/]+\\.html") && page.exists()) {
            try {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.TEXT_HTML)
                        .cacheControl(CacheControl.noStore())
                        .body(page.getContentAsString(StandardCharsets.UTF_8));
            } catch (IOException pageError) {
                log.warn("Not found page is unavailable", pageError);
            }
        }
        return super.handleNoResourceFoundException(exception, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (exception.getCause() instanceof DatabindException mapping && !mapping.getPath().isEmpty()) {
            String field = mapping.getPath().get(0).getPropertyName();
            if (field != null && switch (field) {
                case "price", "budget", "desiredPrice", "pricePerPassenger", "parcelPrice", "agreedPrice", "totalPrice" -> true;
                default -> false;
            }) {
                return handleExceptionInternal(exception,
                        new ApiErrorResponse(400, "validation_failed", Map.of(field, "invalid")), headers, status, request);
            }
        }
        return super.handleHttpMessageNotReadable(exception, headers, status, request);
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ApiErrorResponse> handleMultipart(MultipartException exception) {
        Throwable cause = exception;
        while (cause != null) {
            if (cause instanceof MaxUploadSizeExceededException) {
                return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE)
                        .body(photoTooLargeError(HttpStatus.CONTENT_TOO_LARGE.value()));
            }
            cause = cause.getCause();
        }
        return ResponseEntity.badRequest().body(ApiErrorResponse.of(400, "invalid_multipart_request"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleForbidden(AccessDeniedException exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiErrorResponse.of(403, "forbidden"));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        Map<String, String> fields = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                fields.putIfAbsent(error.getField(), "ValidPrices".equals(error.getCode())
                        ? error.getDefaultMessage() : validationCode(error.getCode())));
        return handleExceptionInternal(exception,
                new ApiErrorResponse(400, "validation_failed", fields), headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        Object response = body instanceof ApiErrorResponse ? body
                : ApiErrorResponse.of(status.value(), switch (status.value()) {
            case 400 -> "invalid_request";
            case 404 -> "not_found";
            case 405 -> "method_not_allowed";
            case 415 -> "unsupported_media_type";
            default -> status.is5xxServerError() ? "internal_error" : "invalid_request";
        });
        return super.handleExceptionInternal(exception, response, headers, status, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception exception) {
        log.error("Unhandled request failure", exception);
        return ResponseEntity.internalServerError().body(ApiErrorResponse.of(500, "internal_error"));
    }

    private static ApiErrorResponse photoTooLargeError(int status) {
        return new ApiErrorResponse(status, "photo_too_large", Map.of("file", "photo_too_large"));
    }

    private static String validationCode(String constraint) {
        if (constraint == null) {
            return "invalid";
        }
        return switch (constraint) {
            case "NotNull", "NotBlank", "NotEmpty" -> "required";
            case "Email" -> "invalid_email";
            case "Size", "Length" -> "invalid_length";
            case "Min", "Max", "DecimalMin", "DecimalMax", "Positive", "PositiveOrZero" -> "out_of_range";
            case "Digits" -> "invalid_precision";
            case "Future", "FutureOrPresent" -> "must_be_future";
            default -> "invalid";
        };
    }
}
