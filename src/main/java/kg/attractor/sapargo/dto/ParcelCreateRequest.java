package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ParcelCreateRequest(
        @NotBlank
        @Size(max = 1000)
        String description
) {
}