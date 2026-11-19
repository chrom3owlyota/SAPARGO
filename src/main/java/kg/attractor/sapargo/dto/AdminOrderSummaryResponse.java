package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.OrderType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminOrderSummaryResponse(
        OrderType type,
        UUID id, String publicId,
        String status,
        UserSummaryResponse customer,
        UserSummaryResponse driver,
        String from,
        String to,
        OffsetDateTime departureAt,
        LocalDate date,
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
