package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.AdminChatResponse;
import kg.attractor.sapargo.dto.ChatAutoReplyRequest;
import kg.attractor.sapargo.dto.ChatAutoReplyResponse;
import kg.attractor.sapargo.dto.ChatMessagePageResponse;
import kg.attractor.sapargo.dto.ChatMessageResponse;
import kg.attractor.sapargo.dto.ChatMessageSendRequest;
import kg.attractor.sapargo.dto.ChatReadRequest;
import kg.attractor.sapargo.dto.ChatReadResponse;
import kg.attractor.sapargo.dto.ChatResponse;
import kg.attractor.sapargo.dto.ChatSummaryResponse;
import kg.attractor.sapargo.dto.ChatUnreadResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.models.enums.OrderType;

import java.util.UUID;

public interface ChatService {
    PageResponse<ChatSummaryResponse> findMine(int page, int size);

    ChatUnreadResponse unreadCount();

    ChatAutoReplyResponse autoReply();

    ChatAutoReplyResponse saveAutoReply(ChatAutoReplyRequest request);

    ChatResponse find(OrderType type, UUID orderId);

    ChatMessagePageResponse messages(OrderType type, UUID orderId, Long before, Long after, Integer limit);

    SendResult send(OrderType type, UUID orderId, ChatMessageSendRequest request);

    ChatReadResponse markRead(OrderType type, UUID orderId, ChatReadRequest request);

    AdminChatResponse adminView(OrderType type, UUID orderId, String reason, Long before, Integer limit);

    record SendResult(ChatMessageResponse message, boolean created) {
    }
}