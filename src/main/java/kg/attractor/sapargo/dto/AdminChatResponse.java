package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.OrderType;

import java.util.List;
import java.util.UUID;

public record AdminChatResponse(
        OrderType orderType,
        UUID orderId,
        String orderStatus,
        OrderConditionsResponse conditions,
        UserSummaryResponse customer,
        UserSummaryResponse driver,
        List<ChatMessageResponse> items,
        boolean hasMore
) {
}