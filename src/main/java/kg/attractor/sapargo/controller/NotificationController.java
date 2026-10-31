package kg.attractor.sapargo.controller;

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

@RestController
public class NotificationController {
    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @GetMapping("/api/notifications")
    public PageResponse<NotificationResponse> mine(@RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return notifications.findMine(page, size);
    }

    @GetMapping("/api/notifications/unread-count")
    public UnreadCountResponse unreadCount() {
        return notifications.unreadCount();
    }

    @PostMapping("/api/notifications/{id}/read")
    public NotificationResponse markRead(@PathVariable UUID id) {
        return notifications.markRead(id);
    }
}
