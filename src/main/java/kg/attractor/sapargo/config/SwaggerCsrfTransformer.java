package kg.attractor.sapargo.config;

import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.core.properties.SwaggerUiOAuthProperties;
import org.springdoc.core.providers.ObjectMapperProvider;
import org.springdoc.webmvc.ui.SwaggerIndexPageTransformer;
import org.springdoc.webmvc.ui.SwaggerWelcomeCommon;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = {"springdoc.swagger-ui.enabled", "springdoc.api-docs.enabled"}, matchIfMissing = true)
public class SwaggerCsrfTransformer extends SwaggerIndexPageTransformer {
    public SwaggerCsrfTransformer(SwaggerUiConfigProperties config, SwaggerUiOAuthProperties oauth,
                                  SwaggerWelcomeCommon welcome, ObjectMapperProvider mapper) {
        super(config, oauth, welcome, mapper);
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
