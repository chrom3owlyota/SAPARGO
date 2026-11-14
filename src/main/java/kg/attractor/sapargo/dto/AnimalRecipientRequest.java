package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kg.attractor.sapargo.models.enums.AnimalRecipientType;

public record AnimalRecipientRequest(
        @NotNull AnimalRecipientType type,
        @Size(max = 100) String name,
        @Size(max = 64) String phone,
        @Size(max = 2) String phoneCountry,
        @Size(max = 1000) String handoverComment
) {}
