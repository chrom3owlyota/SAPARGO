package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.RestrictionType;

import java.time.OffsetDateTime;

public record RestrictionResponse(
        RestrictionType type,
        String reason,
        boolean permanent,
        OffsetDateTime endsAt,
        OffsetDateTime createdAt
) {
}
