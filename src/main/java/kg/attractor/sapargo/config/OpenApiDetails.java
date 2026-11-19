package kg.attractor.sapargo.config;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import kg.attractor.sapargo.dto.ApiErrorResponse;

import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

final class OpenApiDetails {
    private static final ResourceBundle FIELDS = ResourceBundle.getBundle("openapi.fields", Locale.ROOT);
    private static final ResourceBundle PARAMETERS = ResourceBundle.getBundle("openapi.parameters", Locale.ROOT);

    private OpenApiDetails() {}

    static void documentModels(OpenAPI api) {
        ModelConverters.getInstance(true).readAll(ApiErrorResponse.class)
                .forEach(api.getComponents().getSchemas()::putIfAbsent);
        api.getComponents().getSchemas().forEach((model, schema) -> {
            Map<String, Schema> properties = schema.getProperties();
            if (properties == null) return;
            properties.forEach((name, property) -> {
                if (property.getDescription() == null) {
                    String qualified = model + "." + name;
                    String key = FIELDS.containsKey(qualified) ? qualified : name;
                    if (FIELDS.containsKey(key)) property.setDescription(FIELDS.getString(key));
                }
            });
        });
    }

    static void documentOperation(PathItem.HttpMethod method, String path, Operation operation) {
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
            String message = admin ? "Требуется роль ADMIN" : "Проверьте CSRF-токен и права на действие";
            responses.putIfAbsent("403", new ApiResponse().description(message));
        }
        if (operation.getRequestBody() != null && !path.equals("/api/auth/login")) {
            responses.putIfAbsent("400", new ApiResponse().description("Проверьте формат запроса и значения полей"));
        }
        responses.forEach((status, response) -> {
            if (status.startsWith("4") || status.startsWith("5")) {
                var media = new MediaType().schema(new Schema<>().$ref("#/components/schemas/ApiErrorResponse"));
                if (response.getDescription().contains("request_id_reused")) {
                    media.setExample(Map.of("status", 409, "code", "request_id_reused", "fieldErrors", Map.of()));
                }
                response.setContent(new Content().addMediaType("application/json", media));
            }
        });
    }
}
