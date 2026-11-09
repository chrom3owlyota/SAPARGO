package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.OrderType;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ChatSummaryResponse(
        OrderType orderType,
        UUID orderId,
        String orderStatus,
        boolean canSend,
        String myRole,
        UserSummaryResponse interlocutor,
        String from,
        String to,
        OffsetDateTime departureAt,
        LocalDate date,
        ChatLastMessageResponse lastMessage,
        long unreadCount,
        OffsetDateTime lastActivityAt
) {
}