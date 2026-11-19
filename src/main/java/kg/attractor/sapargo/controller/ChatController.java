package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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

@Tag(name = "Переписка")
@RestController
public class ChatController {
    private final ChatService chats;

    public ChatController(ChatService chats) {
        this.chats = chats;
    }

    @Operation(summary = "Посмотреть свои диалоги",
            description = "Список диалогов: действующие договорённости и завершённые или отменённые, если в них есть сообщения. Сначала диалоги с самым свежим сообщением.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/chats")
    public PageResponse<ChatSummaryResponse> mine(@RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return chats.findMine(page, size);
    }

    @Operation(summary = "Посчитать непрочитанные сообщения и диалоги",
            description = "Непрочитанные во всех диалогах: `{\"count\": 3, \"dialogs\": 2}` - сообщений и диалогов, где они есть.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/chats/unread-count")
    public ChatUnreadResponse unreadCount() {
        return chats.unreadCount();
    }

    @Operation(summary = "Получить настройки автоответчика",
            description = "Настройки автоответчика: `{\"enabled\": true, \"text\": \"...\"}`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/chats/auto-reply")
    public ChatAutoReplyResponse autoReply() {
        return chats.autoReply();
    }

    @Operation(summary = "Настроить автоответчик",
            description = "Сохранить настройки автоответчика.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PutMapping("/api/chats/auto-reply")
    public ChatAutoReplyResponse saveAutoReply(@Valid @RequestBody ChatAutoReplyRequest request) {
        return chats.saveAutoReply(request);
    }

    @Operation(summary = "Открыть диалог по заказу",
            description = "Шапка диалога: собеседник, условия заказа, можно ли писать, счётчики.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/chats/{type}/{orderId}")
    public ChatResponse find(@PathVariable OrderType type, @PathVariable UUID orderId) {
        return chats.find(type, orderId);
    }

    @Operation(summary = "Загрузить историю сообщений",
            description = "Участники диалога. Без курсора возвращаются последние сообщения. Используйте before для предыдущей страницы или after для новых сообщений.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/chats/{type}/{orderId}/messages")
    public ChatMessagePageResponse messages(@PathVariable OrderType type, @PathVariable UUID orderId,
                                            @RequestParam(required = false) Long before,
                                            @RequestParam(required = false) Long after,
                                            @RequestParam(required = false) Integer limit) {
        return chats.messages(type, orderId, before, after, limit);
    }

    @Operation(summary = "Отправить сообщение",
            description = "Участник открытого диалога передаёт clientMessageId. При повторе того же сообщения сервер возвращает ранее созданную запись.")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (chat_not_available, chat_closed)")
    @PostMapping("/api/chats/{type}/{orderId}/messages")
    @ApiResponse(responseCode = "201", description = "Сообщение отправлено", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Повтор с тем же clientMessageId", useReturnTypeSchema = true)
    public ResponseEntity<ChatMessageResponse> send(@PathVariable OrderType type, @PathVariable UUID orderId,
                                                    @Valid @RequestBody ChatMessageSendRequest request) {
        ChatService.SendResult result = chats.send(type, orderId, request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.message());
    }

    @Operation(summary = "Отметить сообщения прочитанными",
            description = "Отметить сообщения прочитанными.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PostMapping("/api/chats/{type}/{orderId}/read")
    public ChatReadResponse markRead(@PathVariable OrderType type, @PathVariable UUID orderId,
                                     @Valid @RequestBody ChatReadRequest request) {
        return chats.markRead(type, orderId, request);
    }
}