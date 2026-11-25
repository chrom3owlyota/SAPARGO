package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.dto.NotificationResponse;
import kg.attractor.sapargo.dto.NotificationSummaryResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.UnreadCountResponse;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.models.enums.NotificationCategory;
import kg.attractor.sapargo.models.enums.NotificationRole;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.List;
import java.util.UUID;

@Tag(name = "Уведомления")
@RestController
public class NotificationController {
    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Operation(summary = "Посмотреть свои уведомления",
            description = "Вошедший. page, size, category (ALL, REQUESTS, OFFERS, TRANSPORT) и role (CLIENT, DRIVER). Если роль не указана, возвращается общая история аккаунта.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/api/notifications")
    public PageResponse<NotificationResponse> mine(@RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size,
                                                   @RequestParam(defaultValue = "ALL") NotificationCategory category,
                                                   @RequestParam(required = false) NotificationRole role) {
        if (role != null) return notifications.findMine(page, size, category, role);
        return category == NotificationCategory.ALL
                ? notifications.findMine(page, size) : notifications.findMine(page, size, category);
    }

    @Operation(summary = "Посмотреть уведомления, требующие действия",
            description = "Все актуальные действия для указанной роли и категории, независимо от прочтения и страниц ленты.")
    @GetMapping("/api/notifications/actions")
    public List<NotificationResponse> actionable(@RequestParam(defaultValue = "ALL") NotificationCategory category,
                                                 @RequestParam NotificationRole role) {
        return notifications.actionable(category, role);
    }

    @Operation(summary = "Счётчики уведомлений по категориям",
            description = "Вошедший. counts содержит общее количество по ALL, REQUESTS, OFFERS, TRANSPORT; unreadCount — непрочитанные. Только свои уведомления, включая все страницы. Параметр role ограничивает счётчики выбранной ролью.")
    @ApiResponse(responseCode = "200", description = "Счётчики своих уведомлений", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/api/notifications/summary")
    public NotificationSummaryResponse summary(@RequestParam(required = false) NotificationRole role) {
        return role == null ? notifications.summary() : notifications.summary(role);
    }

    @Operation(summary = "Прочитать все свои уведомления",
            description = "Вошедший, CSRF. Отмечает уведомления выбранной роли (CLIENT по умолчанию) во всех категориях и на всех страницах. Повтор безопасен. 204 без тела.")
    @ApiResponse(responseCode = "204", description = "Все свои уведомления отмечены прочитанными")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @ApiResponse(responseCode = "403", description = "Отсутствует или неверен CSRF-токен (csrf_invalid)")
    @PostMapping("/api/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@RequestParam(defaultValue = "CLIENT") NotificationRole role) {
        notifications.markAllRead(role);
    }

    @Operation(summary = "Посчитать непрочитанные уведомления",
            description = "Вошедший. 200 `{\"count\": 2}`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/api/notifications/unread-count")
    public UnreadCountResponse unreadCount(@RequestParam(required = false) NotificationRole role) {
        return role == null ? notifications.unreadCount() : notifications.unreadCount(role);
    }

    @Operation(summary = "Отметить уведомление прочитанным",
            description = "Только получатель. без тела, CSRF. 200 NotificationResponse с `read=true`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @PostMapping("/api/notifications/{id}/read")
    public NotificationResponse markRead(@PathVariable UUID id, @RequestParam(required = false) NotificationRole role) {
        return role == null ? notifications.markRead(id) : notifications.markRead(id, role);
    }
}
