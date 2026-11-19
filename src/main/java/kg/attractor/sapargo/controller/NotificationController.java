package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.dto.NotificationResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.UnreadCountResponse;
import kg.attractor.sapargo.service.NotificationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Уведомления")
@RestController
public class NotificationController {
    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Operation(summary = "Посмотреть свои уведомления",
            description = "Вошедший. page, size. 200 страница NotificationResponse своих уведомлений.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/api/notifications")
    public PageResponse<NotificationResponse> mine(@RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return notifications.findMine(page, size);
    }

    @Operation(summary = "Посчитать непрочитанные уведомления",
            description = "Вошедший. 200 `{\"count\": 2}`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/api/notifications/unread-count")
    public UnreadCountResponse unreadCount() {
        return notifications.unreadCount();
    }

    @Operation(summary = "Отметить уведомление прочитанным",
            description = "Только получатель. без тела, CSRF. 200 NotificationResponse с `read=true`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @PostMapping("/api/notifications/{id}/read")
    public NotificationResponse markRead(@PathVariable UUID id) {
        return notifications.markRead(id);
    }
}
