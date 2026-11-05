package kg.attractor.sapargo.dto;

import java.util.List;

public record AdminReviewDetailsResponse(AdminReviewResponse review, List<AdminActionResponse> adminActions) {
}
