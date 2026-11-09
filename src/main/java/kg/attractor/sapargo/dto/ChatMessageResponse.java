package kg.attractor.sapargo.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ChatMessageResponse(
        long id,
        UUID senderId,
        String senderRole,
        boolean mine,
        String text,
        OffsetDateTime createdAt,
        UUID clientMessageId,
        boolean automatic
) {
}