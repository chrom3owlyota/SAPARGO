package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.dto.AdminChatResponse;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.service.ChatService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Администрирование · Переписка")
@RestController
public class AdminChatController {
    private final ChatService chats;

    public AdminChatController(ChatService chats) {
        this.chats = chats;
    }

    @Operation(summary = "Открыть переписку по заказу с указанием основания",
            description = "Только ADMIN. Для просмотра переписки требуется основание. Действие попадает в журнал.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Требуется основание просмотра, проверьте курсор и размер выборки")
    @GetMapping("/api/admin/orders/{type}/{orderId}/chat")
    public AdminChatResponse view(@PathVariable OrderType type, @PathVariable UUID orderId,
                                  @RequestParam(required = false) String reason,
                                  @RequestParam(required = false) Long before,
                                  @RequestParam(required = false) Integer limit) {
        return chats.adminView(type, orderId, reason, before, limit);
    }
}