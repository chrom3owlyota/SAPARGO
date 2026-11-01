package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import tools.jackson.databind.JsonNode;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminActionResponse(
        UUID id,
        UserSummaryResponse admin,
        AdminActionType action,
        AdminTargetType targetType,
        String targetKind,
        UUID targetId,
        UUID userId,
        String reason,
        JsonNode changes,
        OffsetDateTime createdAt
) {
}
