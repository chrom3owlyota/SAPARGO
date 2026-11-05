package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.ReviewStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminReviewResponse(
        UUID id,
        AdminReviewUserResponse author,
        AdminReviewUserResponse recipient,
        int rating,
        String text,
        OffsetDateTime createdAt,
        ReviewStatus status,
        OffsetDateTime hiddenAt,
        UserSummaryResponse hiddenBy,
        String hiddenReason,
        OrderType orderType,
        UUID orderId
) {
}
