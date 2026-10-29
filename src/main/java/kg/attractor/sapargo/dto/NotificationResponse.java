package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.NotificationType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        NotificationType type,
        boolean read,
        OffsetDateTime readAt,
        OffsetDateTime createdAt,
        UUID cargoRequestId,
        UUID cargoOfferId,
        String cargoType,
        String from,
        String to,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price,
        String driverName,
        String link
) {
}
