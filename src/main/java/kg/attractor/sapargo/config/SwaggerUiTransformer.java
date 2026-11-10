package kg.attractor.sapargo.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.core.properties.SwaggerUiOAuthProperties;
import org.springdoc.core.providers.ObjectMapperProvider;
import org.springdoc.webmvc.ui.SwaggerIndexPageTransformer;
import org.springdoc.webmvc.ui.SwaggerWelcomeCommon;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.resource.ResourceTransformerChain;
import org.springframework.web.servlet.resource.TransformedResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@ConditionalOnProperty(name = {"springdoc.swagger-ui.enabled", "springdoc.api-docs.enabled"}, matchIfMissing = true)
public class SwaggerUiTransformer extends SwaggerIndexPageTransformer {
    public SwaggerUiTransformer(SwaggerUiConfigProperties config, SwaggerUiOAuthProperties oauth,
                                SwaggerWelcomeCommon welcome, ObjectMapperProvider mapper) {
        super(config, oauth, welcome, mapper);
    }

    @Override
    public Resource transform(HttpServletRequest request, Resource resource, ResourceTransformerChain chain)
            throws IOException {
        Resource transformed = super.transform(request, resource, chain);
        if (!"swagger-ui.css".equals(resource.getFilename())) return transformed;

        String css = transformed.getContentAsString(StandardCharsets.UTF_8) + """

                @media (max-width: 480px) {
                  .swagger-ui .opblock .opblock-section-header {
                    flex-wrap: wrap;
                    gap: 8px;
                  }
                  .swagger-ui .opblock-section-header .try-out.btn-group {
                    flex-basis: 100%;
                    gap: 8px;
                  }
                  .swagger-ui .opblock-section-header .try-out__btn {
                    margin-left: 0;
                  }
                }
                """;
        return new TransformedResource(transformed, css.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    protected String addCSRF(String html) {
        return html.replace("presets: [", """
                requestInterceptor: async (request) => {
                  const url = new URL(request.url, window.location.origin);
                  const method = (request.method || 'GET').toUpperCase();
                  if (url.origin !== window.location.origin || ['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method)) {
                    return request;
                  }
                  const response = await fetch(new URL('../api/csrf', window.location.href), {
                    credentials: 'same-origin',
                    cache: 'no-store'
                  });
                  if (!response.ok) throw new Error('Не удалось получить CSRF-токен. Повторите запрос.');
                  const csrf = await response.json();
                  request.headers = request.headers || {};
                  request.headers[csrf.headerName] = csrf.token;
                  return request;
                },
                presets: [""");
    }
}
