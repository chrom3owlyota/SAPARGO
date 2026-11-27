package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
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
        UserSummaryResponse user,
        String reason,
        @Schema(implementation = Object.class, description = "Изменённые поля и значения до и после действия") JsonNode changes,
        OffsetDateTime createdAt
) {
}