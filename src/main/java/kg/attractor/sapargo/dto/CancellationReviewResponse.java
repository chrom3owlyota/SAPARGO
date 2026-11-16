package kg.attractor.sapargo.dto;

import java.util.List;

public record CancellationReviewResponse(
        CancellationReviewSummaryResponse review,
        CancellationRulesResponse rules,
        List<CancellationResponse> cancellations,
        List<CancellationReviewSummaryResponse> previousReviews,
        List<AdminRestrictionResponse> activeRestrictions
) {
}