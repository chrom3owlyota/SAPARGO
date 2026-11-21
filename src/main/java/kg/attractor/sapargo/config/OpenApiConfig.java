package kg.attractor.sapargo.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import jakarta.validation.constraints.NotBlank;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.PropertyCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.AntPathMatcher;

import java.util.Arrays;
import java.util.List;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI sapargoApi() {
        return new OpenAPI()
                .info(new Info().title("SaparGO API").version("1.0")
                        .description("""
                                Для входа откройте **Авторизация → POST /api/auth/login**, нажмите **Try it out**,
                                введите email и пароль тестового аккаунта, затем **Execute**.
                                Ответ 204 означает успешный вход. **GET /api/account** показывает текущий аккаунт.

                                Браузер передаёт сессию автоматически. Cookie и CSRF-токен вручную вводить не нужно.
                                Перед каждым изменяющим запросом Swagger получает свежий CSRF-токен.
                                Для смены аккаунта выполните **POST /api/auth/logout**, затем войдите снова.

                                Операции изменяют данные запущенного приложения. Доступ зависит от роли и владельца записи.
                                Административные запросы `/api/admin/**` доступны только администратору.
                                """))
                .servers(List.of(new Server().url("/")))
                .components(new Components().addSecuritySchemes("session", new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.COOKIE).name("JSESSIONID")
                        .description("Сессия создаётся через POST /api/auth/login и передаётся браузером автоматически.")))
                .addSecurityItem(new SecurityRequirement().addList("session"));
    }

    @Bean
    public PropertyCustomizer nonBlankStringDocumentation() {
        return (schema, type) -> {
            var annotations = type.getCtxAnnotations();
            if (annotations != null && Arrays.stream(annotations).anyMatch(NotBlank.class::isInstance)) {
                // Bean Validation applies @Size after this hook. Finalize the combined minimum in documentModels.
                schema.addExtension(OpenApiDetails.NON_BLANK, true);
            }
            return schema;
        };
    }

    @Bean
    public OpenApiCustomizer authenticationDocumentation() {
        return api -> {
            var login = new Operation().operationId("login").tags(List.of("Авторизация"))
                    .description("Вход по email и паролю. При успехе браузер получает сессионную cookie.")
                    .summary("Войти в аккаунт").security(List.of())
                    .requestBody(new RequestBody().required(true).content(new Content()
                            .addMediaType("application/x-www-form-urlencoded", new MediaType().schema(new ObjectSchema()
                                    .addProperty("email", new StringSchema().format("email"))
                                    .addProperty("password", new StringSchema().format("password").writeOnly(true))
                                    .required(List.of("email", "password"))))))
                    .responses(new ApiResponses()
                            .addApiResponse("204", new ApiResponse().description("Вход выполнен"))
                            .addApiResponse("401", new ApiResponse().description("Неверный email или пароль (invalid_credentials)"))
                            .addApiResponse("403", new ApiResponse().description("Аккаунт заблокирован или неверный CSRF-токен")));
            api.path("/api/auth/login", new PathItem().post(login));
            api.path("/api/auth/logout", new PathItem().post(new Operation().operationId("logout")
                    .description("Завершает сессию в этом браузере и сбрасывает авторизацию.")
                    .tags(List.of("Авторизация")).summary("Выйти из текущего аккаунта").security(List.of())
                    .responses(new ApiResponses()
                            .addApiResponse("204", new ApiResponse().description("Сессия завершена"))
                            .addApiResponse("403", new ApiResponse().description("Неверный CSRF-токен")))));

            OpenApiDetails.documentModels(api);
            AntPathMatcher matcher = new AntPathMatcher();
            api.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((method, operation) -> {
                boolean publicGet = method == PathItem.HttpMethod.GET && Arrays.stream(SecurityConfig.PUBLIC_API_GET_PATHS)
                        .anyMatch(pattern -> matcher.match(pattern, path));
                boolean publicPost = method == PathItem.HttpMethod.POST && Arrays.stream(SecurityConfig.PUBLIC_API_POST_PATHS)
                        .anyMatch(pattern -> matcher.match(pattern, path));
                if (publicGet || publicPost) operation.setSecurity(List.of());
                OpenApiDetails.documentOperation(api, method, path, operation);
            }));
        };
    }
}
