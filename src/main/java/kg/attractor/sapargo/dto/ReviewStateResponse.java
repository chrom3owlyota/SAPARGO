package kg.attractor.sapargo.dto;

public record ReviewStateResponse(boolean canReview, UserSummaryResponse recipient, ReviewResponse myReview) {
}
