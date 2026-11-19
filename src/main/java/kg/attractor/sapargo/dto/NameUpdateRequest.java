package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import kg.attractor.sapargo.validation.AccountRules;

@Schema(description = "Отображаемое имя аккаунта.", example = """
        {"name": "Айдана"}
        """)
public record NameUpdateRequest(
        @NotBlank @Size(max = AccountRules.NAME_MAX_LENGTH) String name
) {
    public NameUpdateRequest {
        name = AccountRules.normalizeName(name);
    }
}
