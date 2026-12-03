package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.OrderType;

import java.util.UUID;

public record ChatResponse(
        OrderType orderType,
        UUID orderId,
        String orderStatus,
        boolean canSend,
        String myRole,
        UserSummaryResponse interlocutor,
        OrderConditionsResponse conditions,
        String link,
        long lastMessageId,
        long lastReadMessageId,
        long unreadCount,
        long interlocutorLastReadMessageId
) {
}