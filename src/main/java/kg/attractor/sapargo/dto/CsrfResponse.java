package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Токен привязан к текущей сессии. Swagger UI получает его перед отправкой формы.", example = """
        {"headerName": "X-CSRF-TOKEN", "token": "SESSION_TOKEN_EXAMPLE"}
        """)
public record CsrfResponse(String headerName, String token) {
}
