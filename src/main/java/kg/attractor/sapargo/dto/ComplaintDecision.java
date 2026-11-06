package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.*;
import kg.attractor.sapargo.models.enums.ComplaintResult;

public record ComplaintDecision(@NotNull ComplaintResult result, @NotBlank @Size(max = 1000) String explanation) {
}
