package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.AdminChatResponse;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.service.ChatService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class AdminChatController {
    private final ChatService chats;

    public AdminChatController(ChatService chats) {
        this.chats = chats;
    }

    @GetMapping("/api/admin/orders/{type}/{orderId}/chat")
    public AdminChatResponse view(@PathVariable OrderType type, @PathVariable UUID orderId,
                                  @RequestParam(required = false) String reason,
                                  @RequestParam(required = false) Long before,
                                  @RequestParam(required = false) Integer limit) {
        return chats.adminView(type, orderId, reason, before, limit);
    }
}