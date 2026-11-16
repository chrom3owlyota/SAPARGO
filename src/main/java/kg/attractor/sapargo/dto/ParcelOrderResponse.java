package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.ContactMethod;
import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ParcelOrderResponse(
        UUID id, String publicId,
        UserSummaryResponse sender,
        LocationResponse from,
        LocationResponse to,
        String category,
        String description,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal weightKg,
        String dimensions,
        LocalDate date,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal budget,
        ParcelOrderStatus status,
        boolean active,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        ContactMethod contactMethod
) {
    public ParcelOrderResponse(UUID id, String publicId, UserSummaryResponse sender, LocationResponse from,
            LocationResponse to, String category, String description, BigDecimal weightKg, String dimensions,
            LocalDate date, BigDecimal budget, ParcelOrderStatus status, boolean active, OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {
        this(id, publicId, sender, from, to, category, description, weightKg, dimensions, date, budget, status,
                active, createdAt, updatedAt, null);
    }

}
