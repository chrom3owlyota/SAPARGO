package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.RestrictionStatus;
import kg.attractor.sapargo.models.enums.RestrictionType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminRestrictionResponse(
        UUID id,
        UUID userId,
        RestrictionType type,
        RestrictionStatus status,
        String reason,
        boolean permanent,
        OffsetDateTime endsAt,
        OffsetDateTime createdAt,
        UserSummaryResponse createdBy,
        OffsetDateTime liftedAt,
        UserSummaryResponse liftedBy,
        String liftReason
) {
}
