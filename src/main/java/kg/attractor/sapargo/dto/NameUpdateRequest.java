package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NameUpdateRequest(
        @NotBlank @Size(max = 100) String name
) {}
