package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kg.attractor.sapargo.models.enums.CancellationDecision;

import java.time.OffsetDateTime;

public record CancellationDecisionRequest(
        @NotNull CancellationDecision decision,
        @NotBlank @Size(max = 1000) String reason,
        boolean permanent,
        @JsonFormat(without = JsonFormat.Feature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
        OffsetDateTime endsAt
) {
}