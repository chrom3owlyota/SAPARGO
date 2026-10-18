package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.ParcelCategory;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ParcelOrderResponse(
        UUID id,
        UserSummaryResponse sender,
        LocationResponse from,
        LocationResponse to,
        ParcelCategory category,
        String description,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal weightKg,
        String dimensions,
        LocalDate date,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal budget,
        ParcelOrderStatus status,
        boolean active,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
