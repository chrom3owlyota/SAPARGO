package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import kg.attractor.sapargo.validation.AccountRules;

public record NameUpdateRequest(
        @NotBlank @Size(max = AccountRules.NAME_MAX_LENGTH) String name
) {
    public NameUpdateRequest {
        name = AccountRules.normalizeName(name);
    }
}
