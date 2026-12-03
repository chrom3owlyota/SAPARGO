package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AdminChatResponse;
import kg.attractor.sapargo.dto.ChatAutoReplyRequest;
import kg.attractor.sapargo.dto.ChatAutoReplyResponse;
import kg.attractor.sapargo.dto.ChatLastMessageResponse;
import kg.attractor.sapargo.dto.ChatMessagePageResponse;
import kg.attractor.sapargo.dto.ChatMessageResponse;
import kg.attractor.sapargo.dto.ChatMessageSendRequest;
import kg.attractor.sapargo.dto.ChatReadRequest;
import kg.attractor.sapargo.dto.ChatReadResponse;
import kg.attractor.sapargo.dto.ChatResponse;
import kg.attractor.sapargo.dto.ChatSummaryResponse;
import kg.attractor.sapargo.dto.ChatUnreadResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.UserSummaryResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.ChatConversation;
import kg.attractor.sapargo.models.ChatMessage;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.ChatConversationRepository;
import kg.attractor.sapargo.repository.ChatMessageRepository;
import kg.attractor.sapargo.repository.ChatQueryRepository;
import kg.attractor.sapargo.service.AdminActionService;
import kg.attractor.sapargo.service.ChatService;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.moderation.CargoModerationService;
import kg.attractor.sapargo.service.moderation.FreeTransportModerationService;
import kg.attractor.sapargo.service.moderation.ModeratedOrder;
import kg.attractor.sapargo.service.moderation.ParcelModerationService;
import kg.attractor.sapargo.service.moderation.RideModerationService;
import kg.attractor.sapargo.service.moderation.TripModerationService;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.conflict;
import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;

@Service
@Transactional(readOnly = true)
public class ChatServiceImpl implements ChatService {
    private static final String CUSTOMER = "CUSTOMER";
    private static final String DRIVER = "DRIVER";
    private static final String COMPLETED = "COMPLETED";
    private static final int DEFAULT_LIMIT = 30;
    private static final int MAX_LIMIT = 100;
    private static final int PREVIEW_LENGTH = 200;
    private static final int MAX_REASON_LENGTH = 1000;

    private final UserService users;
    private final TripModerationService trips;
    private final CargoModerationService cargo;
    private final ParcelModerationService parcels;
    private final RideModerationService rides;
    private final FreeTransportModerationService freeTransports;
    private final ChatConversationRepository conversations;
    private final ChatMessageRepository messages;
    private final ChatQueryRepository queries;
    private final AdminActionService actions;
    private final ComplaintService complaints;

    public ChatServiceImpl(UserService users,
                           TripModerationService trips,
                           CargoModerationService cargo,
                           ParcelModerationService parcels,
                           RideModerationService rides,
                           FreeTransportModerationService freeTransports,
                           ChatConversationRepository conversations,
                           ChatMessageRepository messages,
                           ChatQueryRepository queries,
                           AdminActionService actions,
                           ComplaintService complaints) {
        this.users = users;
        this.trips = trips;
        this.cargo = cargo;
        this.parcels = parcels;
        this.rides = rides;
        this.freeTransports = freeTransports;
        this.conversations = conversations;
        this.messages = messages;
        this.queries = queries;
        this.actions = actions;
        this.complaints = complaints;
    }

    @Override
    public PageResponse<ChatSummaryResponse> findMine(int page, int size) {
        pageRequest(page, size);
        UUID userId = users.getCurrentUser().getId();
        List<ChatSummaryResponse> items = queries.findDialogs(userId, size, (long) page * size).stream()
                .map(row -> summary(row, userId)).toList();
        return new PageResponse<>(items, page, size, queries.countDialogs(userId));
    }

    @Override
    public ChatUnreadResponse unreadCount() {
        UUID userId = users.getCurrentUser().getId();
        return new ChatUnreadResponse(queries.totalUnread(userId), queries.unreadDialogs(userId));
    }

    @Override
    public ChatAutoReplyResponse autoReply() {
        ChatQueryRepository.AutoReply value = queries.findAutoReply(users.getCurrentUser().getId());
        return new ChatAutoReplyResponse(value.enabled(), value.text());
    }

    @Override
    @Transactional
    public ChatAutoReplyResponse saveAutoReply(ChatAutoReplyRequest request) {
        String text = request.text() == null ? "" : request.text().strip();
        if (request.enabled() && text.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("text", "required"));
        }
        queries.saveAutoReply(users.getCurrentUser().getId(), request.enabled(), text);
        return new ChatAutoReplyResponse(request.enabled(), text);
    }

    @Override
    public ChatResponse find(OrderType type, UUID orderId) {
        User user = users.getCurrentUser();
        ModeratedOrder order = participantOrder(type, orderId, user, false);
        Optional<ChatConversation> conversation = conversations.findByOrderTypeAndOrderId(type, orderId);
        requireReadable(order, conversation);
        boolean customer = order.customer().getId().equals(user.getId());
        User interlocutor = customer ? order.driver() : order.customer();
        long lastMessageId = conversation.map(value -> messages.maxId(value.getId())).orElse(0L);
        long lastRead = conversation.map(value -> queries.lastRead(value.getId(), user.getId())).orElse(0L);
        long unread = conversation.map(value -> queries.unread(value.getId(), user.getId())).orElse(0L);
        long interlocutorRead = conversation.map(value -> queries.lastRead(value.getId(), interlocutor.getId()))
                .orElse(0L);
        return new ChatResponse(type, orderId, order.status(), order.agreed(), customer ? CUSTOMER : DRIVER,
                new UserSummaryResponse(interlocutor.getId(), interlocutor.getName()), order.conditions(),
                order.link(), lastMessageId, lastRead, unread, interlocutorRead);
    }

    @Override
    public ChatMessagePageResponse messages(OrderType type, UUID orderId, Long before, Long after, Integer limit) {
        User user = users.getCurrentUser();
        ModeratedOrder order = participantOrder(type, orderId, user, false);
        Optional<ChatConversation> conversation = conversations.findByOrderTypeAndOrderId(type, orderId);
        requireReadable(order, conversation);
        ChatMessagePageResponse page = page(conversation, order.customer().getId(), user.getId(), before, after, limit);
        UUID interlocutorId = order.customer().getId().equals(user.getId())
                ? order.driver().getId()
                : order.customer().getId();
        long interlocutorRead = conversation.map(value -> queries.lastRead(value.getId(), interlocutorId)).orElse(0L);
        return new ChatMessagePageResponse(page.items(), page.hasMore(), interlocutorRead);
    }

    @Override
    @Transactional
    public SendResult send(OrderType type, UUID orderId, ChatMessageSendRequest request) {
        String text = messageText(request.text());
        User user = users.getCurrentUser();
        ModeratedOrder order = participantOrder(type, orderId, user, true);
        Optional<ChatConversation> existing = conversations.findByOrderTypeAndOrderId(type, orderId);
        if (!order.agreed()) {
            throw conflict(existing.isPresent() || COMPLETED.equals(order.status()) ? "chat_closed" : "chat_not_available");
        }
        ChatConversation conversation = existing.orElseGet(() -> create(order));
        UUID customerId = order.customer().getId();
        Optional<ChatMessage> duplicate = messages.findByConversationIdAndSenderIdAndClientMessageId(
                conversation.getId(), user.getId(), request.clientMessageId());
        if (duplicate.isPresent()) {
            return new SendResult(toResponse(duplicate.get(), customerId, user.getId()), false);
        }
        ChatMessage message = new ChatMessage();
        message.setConversationId(conversation.getId());
        message.setSenderId(user.getId());
        message.setClientMessageId(request.clientMessageId());
        message.setBody(text);
        message = messages.saveAndFlush(message);
        queries.markRead(conversation.getId(), user.getId(), message.getId());
        UUID recipientId = user.getId().equals(customerId) ? order.driver().getId() : customerId;
        queries.autoReply(conversation.getId(), recipientId);
        return new SendResult(toResponse(message, customerId, user.getId()), true);
    }

    @Override
    @Transactional
    public ChatReadResponse markRead(OrderType type, UUID orderId, ChatReadRequest request) {
        User user = users.getCurrentUser();
        ModeratedOrder order = participantOrder(type, orderId, user, false);
        Optional<ChatConversation> conversation = conversations.findByOrderTypeAndOrderId(type, orderId);
        requireReadable(order, conversation);
        if (conversation.isEmpty()) {
            return new ChatReadResponse(0, 0);
        }
        UUID conversationId = conversation.get().getId();
        long target = Math.min(request.lastMessageId(), messages.maxId(conversationId));
        if (target > 0) {
            queries.markRead(conversationId, user.getId(), target);
        }
        return new ChatReadResponse(queries.lastRead(conversationId, user.getId()),
                queries.unread(conversationId, user.getId()));
    }

    @Override
    @Transactional
    public AdminChatResponse adminView(OrderType type, UUID orderId, String reason, Long before, Integer limit) {
        String cleanReason = reason == null ? "" : reason.trim();
        if (cleanReason.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("reason", "required"));
        }
        if (cleanReason.length() > MAX_REASON_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("reason", "invalid_length"));
        }
        User admin = users.getCurrentUser();
        if (admin.getRoles().stream().noneMatch(role -> role.getRoleName()
                == RoleName.ADMIN)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden");
        }
        UUID complaintId = complaints.requireReview(type, orderId);
        ModeratedOrder order = load(type, orderId, false);
        Optional<ChatConversation> conversation = conversations.findByOrderTypeAndOrderId(type, orderId);
        ChatMessagePageResponse page = page(conversation, order.customer().getId(), null, before, null, limit);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("complaintId", complaintId);
        details.put("before", before);
        details.put("limit", limit == null ? DEFAULT_LIMIT : limit);
        details.put("messages", page.items().size());
        actions.record(admin, AdminActionType.CHAT_VIEWED, AdminTargetType.ORDER, type.name(), orderId, null,
                cleanReason, details);
        return new AdminChatResponse(type, orderId, order.status(), order.conditions(),
                new UserSummaryResponse(order.customer().getId(), order.customer().getName()),
                new UserSummaryResponse(order.driver().getId(), order.driver().getName()),
                page.items(), page.hasMore());
    }

    private ChatConversation create(ModeratedOrder order) {
        queries.ensureConversation(order.type(), order.id(), order.customer().getId(), order.driver().getId());
        return conversations.findByOrderTypeAndOrderId(order.type(), order.id())
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error"));
    }

    private ChatMessagePageResponse page(Optional<ChatConversation> conversation, UUID customerId, UUID viewerId,
                                         Long before, Long after, Integer limit) {
        int size = limit == null ? DEFAULT_LIMIT : limit;
        if (size < 1 || size > MAX_LIMIT || (before != null && after != null)
                || (before != null && before < 1) || (after != null && after < 0)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        if (conversation.isEmpty()) {
            return new ChatMessagePageResponse(List.of(), false);
        }
        UUID conversationId = conversation.get().getId();
        PageRequest window = PageRequest.of(0, size + 1);
        List<ChatMessage> rows;
        if (after != null) {
            rows = new ArrayList<>(messages.findAfter(conversationId, after, window));
        } else {
            rows = new ArrayList<>(before == null
                    ? messages.findLatest(conversationId, window)
                    : messages.findBefore(conversationId, before, window));
        }
        boolean hasMore = rows.size() > size;
        if (hasMore) {
            rows = new ArrayList<>(rows.subList(0, size));
        }
        if (after == null) {
            Collections.reverse(rows);
        }
        return new ChatMessagePageResponse(rows.stream()
                .map(message -> toResponse(message, customerId, viewerId)).toList(), hasMore);
    }

    private ModeratedOrder participantOrder(OrderType type, UUID orderId, User user, boolean lock) {
        ModeratedOrder order = load(type, orderId, lock);
        if (!order.customer().getId().equals(user.getId()) && !order.driver().getId().equals(user.getId())) {
            throw OfferMapper.notFound();
        }
        return order;
    }

    private void requireReadable(ModeratedOrder order, Optional<ChatConversation> conversation) {
        if (!order.agreed() && conversation.isEmpty() && !COMPLETED.equals(order.status())) {
            throw conflict("chat_not_available");
        }
    }

    private ModeratedOrder load(OrderType type, UUID id, boolean lock) {
        return switch (type) {
            case PASSENGER -> trips.passenger(id, lock);
            case PARCEL -> trips.parcel(id, lock);
            case CARGO, ANIMALS -> cargo.cargo(type, id, lock);
            case PARCEL_ORDER -> parcels.parcelOrder(id, lock);
            case RIDE -> rides.ride(id, lock);
            case FREE_TRANSPORT -> freeTransports.freeTransport(id, lock);
        };
    }

    private static String messageText(String text) {
        String value = text == null ? "" : text.strip();
        if (value.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("text", "required"));
        }
        return value;
    }

    private static ChatMessageResponse toResponse(ChatMessage message, UUID customerId, UUID viewerId) {
        boolean mine = message.getSenderId().equals(viewerId);
        return new ChatMessageResponse(message.getId(), message.getSenderId(),
                message.getSenderId().equals(customerId) ? CUSTOMER : DRIVER, mine, message.getBody(),
                toBishkek(message.getCreatedAt()), mine ? message.getClientMessageId() : null,
                message.isAutomatic());
    }

    private static ChatSummaryResponse summary(ChatQueryRepository.DialogRow row, UUID userId) {
        boolean customer = row.customerId().equals(userId);
        UserSummaryResponse interlocutor = customer
                ? new UserSummaryResponse(row.driverId(), row.driverName())
                : new UserSummaryResponse(row.customerId(), row.customerName());
        ChatLastMessageResponse last = row.lastMessageId() == null ? null : new ChatLastMessageResponse(
                row.lastMessageId(), preview(row.lastMessageText()), userId.equals(row.lastMessageSenderId()),
                row.lastMessageAutomatic(), toBishkek(row.lastMessageAt()));
        return new ChatSummaryResponse(row.type(), row.id(), row.status(), row.active(), customer ? CUSTOMER : DRIVER,
                interlocutor, row.from(), row.to(), toBishkek(row.departureAt()), row.date(), last, row.unreadCount(),
                toBishkek(row.lastActivityAt()));
    }

    private static String preview(String text) {
        if (text == null || text.length() <= PREVIEW_LENGTH) return text;
        return text.substring(0, PREVIEW_LENGTH);
    }
}