package kg.attractor.sapargo.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record StatusHistoryResponse(
        String entity,
        UUID entityId,
        String status,
        OffsetDateTime changedAt,
        boolean byAdmin,
        String reason
) {
}
