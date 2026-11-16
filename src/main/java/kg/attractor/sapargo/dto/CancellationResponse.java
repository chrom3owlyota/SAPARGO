package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.RoleName;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CancellationResponse(
        UUID id,
        OrderType orderType,
        UUID orderId,
        RoleName initiatorRole,
        String reason,
        OffsetDateTime cancelledAt,
        boolean excused,
        String excusedReason,
        UserSummaryResponse excusedBy,
        OffsetDateTime excusedAt
) {
}