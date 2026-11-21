package kg.attractor.sapargo.config;

import com.fasterxml.jackson.core.type.TypeReference;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.util.Json31;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import kg.attractor.sapargo.controller.PhoneCountryController.CountryResponse;
import kg.attractor.sapargo.dto.ApiErrorResponse;
import kg.attractor.sapargo.models.enums.PhoneCountry;

import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.regex.Pattern;

final class OpenApiDetails {
    private static final ResourceBundle FIELDS = ResourceBundle.getBundle("openapi.fields", Locale.ROOT);
    private static final ResourceBundle PARAMETERS = ResourceBundle.getBundle("openapi.parameters", Locale.ROOT);

    static final String NON_BLANK = "x-sapargo-nonblank";

    // Controller descriptions end with the applicable API codes, e.g. "(no_seats, publication_closed)".
    private static final Pattern ERROR_CODES = Pattern.compile("\\(([a-z][a-z0-9_]*)(?:, [a-z][a-z0-9_]*)*\\)$");

    private static final Map<String, Object> REQUEST_EXAMPLES = loadRequestExamples();

    private OpenApiDetails() {}

    private static Map<String, Object> loadRequestExamples() {
        var resource = new ClassPathResource("openapi/request-examples.json");
        try (var input = resource.getInputStream()) {
            return Json31.mapper().readValue(input, new TypeReference<>() {});
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + resource, e);
        }
    }

    static void documentModels(OpenAPI api) {
        ModelConverters.getInstance(true).readAll(ApiErrorResponse.class)
                .forEach(api.getComponents().getSchemas()::putIfAbsent);
        api.getComponents().getSchemas().get("CountryResponse").setExample(CountryResponse.from(PhoneCountry.KG));
        api.getComponents().getSchemas().forEach((model, schema) -> {
            if (schema.getExample() == null && REQUEST_EXAMPLES.containsKey(model)) {
                schema.setExample(REQUEST_EXAMPLES.get(model));
            }
            Map<String, Schema> properties = schema.getProperties();
            if (properties == null) return;
            properties.forEach((name, property) -> {
                if (property.getExtensions() != null && property.getExtensions().remove(NON_BLANK) != null
                        && (property.getMinLength() == null || property.getMinLength() < 1)) {
                    property.setMinLength(1);
                }
                if (property.getDescription() == null) {
                    String qualified = model + "." + name;
                    String key = FIELDS.containsKey(qualified) ? qualified : name;
                    if (FIELDS.containsKey(key)) property.setDescription(FIELDS.getString(key));
                }
            });
        });
    }

    static void documentOperation(OpenAPI api, PathItem.HttpMethod method, String path, Operation operation) {
        boolean admin = path.startsWith("/api/admin/");
        boolean sessionRequired = operation.getSecurity() == null || !operation.getSecurity().isEmpty();
        if (operation.getParameters() != null) {
            operation.getParameters().forEach(parameter -> {
                String name = parameter.getName();
                if (parameter.getDescription() == null && PARAMETERS.containsKey(name)) {
                    parameter.setDescription(PARAMETERS.getString(name));
                }
            });
        }
        var responses = operation.getResponses();
        if (sessionRequired) responses.putIfAbsent("401", new ApiResponse().description("Требуется действующая сессия (authentication_required)"));
        if (admin || method != PathItem.HttpMethod.GET) {
            String message = admin ? "Требуется роль ADMIN (forbidden)" : "Проверьте CSRF-токен и права на действие";
            responses.putIfAbsent("403", new ApiResponse().description(message));
        }
        if (operation.getRequestBody() != null && !path.equals("/api/auth/login")) {
            responses.putIfAbsent("400", new ApiResponse().description("Проверьте формат запроса и значения полей"));
        }
        if (operation.getRequestBody() != null && operation.getRequestBody().getContent() != null
                && operation.getRequestBody().getContent().containsKey("multipart/form-data")) {
            responses.putIfAbsent("413", new ApiResponse().description("Превышен предел размера загрузки (photo_too_large)"));
        }
        responses.forEach((status, response) -> {
            if (!status.matches("[45][0-9]{2}")) return;
            var content = response.getContent();
            if (content == null) response.setContent(content = new Content());
            var media = content.computeIfAbsent("application/json", ignored -> new MediaType());
            media.setSchema(new Schema<>().$ref("#/components/schemas/ApiErrorResponse"));
            if (media.getExample() == null && media.getExamples() == null) {
                media.setExample(errorExample(api, method, operation, Integer.parseInt(status), response.getDescription()));
            }
        });
    }

    private static ApiErrorResponse errorExample(OpenAPI api, PathItem.HttpMethod method, Operation operation,
                                                 int status, String description) {
        var codes = ERROR_CODES.matcher(description);
        String code = codes.find() ? codes.group(1) : switch (status) {
            case 400 -> "invalid_request";
            case 403 -> method == PathItem.HttpMethod.GET ? "forbidden" : "csrf_invalid";
            case 404 -> "not_found";
            case 409 -> "invalid_state";
            default -> null;
        };
        if (code == null) return null;
        if (code.equals("photo_too_large")) {
            return new ApiErrorResponse(status, code, Map.of("file", code));
        }
        if (code.equals("validation_failed")) {
            var body = operation.getRequestBody();
            var json = body == null || body.getContent() == null ? null : body.getContent().get("application/json");
            var ref = json == null || json.getSchema() == null ? null : json.getSchema().get$ref();
            var schema = ref == null ? null : api.getComponents().getSchemas().get(ref.substring(ref.lastIndexOf('/') + 1));
            if (schema != null && schema.getRequired() != null && !schema.getRequired().isEmpty()) {
                return new ApiErrorResponse(status, code, Map.of((String) schema.getRequired().get(0), "required"));
            }
            return ApiErrorResponse.of(status, "invalid_request");
        }
        return ApiErrorResponse.of(status, code);
    }
}
