package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.NotificationType;
import kg.attractor.sapargo.models.enums.RestrictionType;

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
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price,
        String driverName,
        String reason,
        RestrictionType restrictionType,
        OffsetDateTime endsAt,
        String targetType,
        UUID targetId,
        String link,
        String requestKind,
        String publicId
) {
}
