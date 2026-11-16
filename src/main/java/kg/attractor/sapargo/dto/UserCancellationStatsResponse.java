package kg.attractor.sapargo.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record UserCancellationStatsResponse(
        CancellationRulesResponse rules,
        OffsetDateTime periodFrom,
        OffsetDateTime periodTo,
        List<CancellationStatsResponse> roles,
        UUID openReviewId
) {
}