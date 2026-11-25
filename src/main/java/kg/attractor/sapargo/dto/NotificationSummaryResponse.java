package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.NotificationCategory;

import java.util.Map;

public record NotificationSummaryResponse(Map<NotificationCategory, Long> counts, long unreadCount) {
}
