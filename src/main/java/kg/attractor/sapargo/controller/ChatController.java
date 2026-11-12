package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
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
import kg.attractor.sapargo.service.ChatService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class ChatController {
    private final ChatService chats;

    public ChatController(ChatService chats) {
        this.chats = chats;
    }

    @GetMapping("/api/chats")
    public PageResponse<ChatSummaryResponse> mine(@RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return chats.findMine(page, size);
    }

    @GetMapping("/api/chats/unread-count")
    public ChatUnreadResponse unreadCount() {
        return chats.unreadCount();
    }

    @GetMapping("/api/chats/auto-reply")
    public ChatAutoReplyResponse autoReply() {
        return chats.autoReply();
    }

    @PutMapping("/api/chats/auto-reply")
    public ChatAutoReplyResponse saveAutoReply(@Valid @RequestBody ChatAutoReplyRequest request) {
        return chats.saveAutoReply(request);
    }

    @GetMapping("/api/chats/{type}/{orderId}")
    public ChatResponse find(@PathVariable OrderType type, @PathVariable UUID orderId) {
        return chats.find(type, orderId);
    }

    @GetMapping("/api/chats/{type}/{orderId}/messages")
    public ChatMessagePageResponse messages(@PathVariable OrderType type, @PathVariable UUID orderId,
                                            @RequestParam(required = false) Long before,
                                            @RequestParam(required = false) Long after,
                                            @RequestParam(required = false) Integer limit) {
        return chats.messages(type, orderId, before, after, limit);
    }

    @PostMapping("/api/chats/{type}/{orderId}/messages")
    @ApiResponse(responseCode = "201", description = "Сообщение отправлено", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Повтор с тем же clientMessageId", useReturnTypeSchema = true)
    public ResponseEntity<ChatMessageResponse> send(@PathVariable OrderType type, @PathVariable UUID orderId,
                                                    @Valid @RequestBody ChatMessageSendRequest request) {
        ChatService.SendResult result = chats.send(type, orderId, request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.message());
    }

    @PostMapping("/api/chats/{type}/{orderId}/read")
    public ChatReadResponse markRead(@PathVariable OrderType type, @PathVariable UUID orderId,
                                     @Valid @RequestBody ChatReadRequest request) {
        return chats.markRead(type, orderId, request);
    }
}