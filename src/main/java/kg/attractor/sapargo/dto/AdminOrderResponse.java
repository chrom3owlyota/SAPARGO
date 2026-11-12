package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.OrderType;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdminOrderResponse(
        OrderType type,
        UUID id, String publicId,
        String status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OrderConditionsResponse conditions,
        List<OrderParticipantResponse> participants,
        List<StatusHistoryResponse> history,
        List<AdminActionResponse> adminActions,
        boolean cancellable,
        String link
) {
}
