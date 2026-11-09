package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChatAutoReplyRequest(
        @NotNull Boolean enabled,
        @Size(max = 500) String text
) {
}