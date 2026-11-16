package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.CancellationDecision;
import kg.attractor.sapargo.models.enums.CancellationReviewStatus;
import kg.attractor.sapargo.models.enums.RoleName;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CancellationReviewSummaryResponse(
        UUID id,
        CancellationUserResponse user,
        RoleName role,
        CancellationReviewStatus status,
        OffsetDateTime periodFrom,
        OffsetDateTime periodTo,
        long agreedOrders,
        long cancelledOrders,
        int sharePercent,
        CancellationDecision decision,
        String decisionReason,
        UserSummaryResponse decidedBy,
        OffsetDateTime decidedAt,
        UUID restrictionId,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}