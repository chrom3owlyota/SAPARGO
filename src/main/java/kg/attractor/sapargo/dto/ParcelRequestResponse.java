package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.ParcelRequestStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ParcelRequestResponse(
        UUID id, String publicId,
        UUID tripId,
        UserSummaryResponse sender,
        String description,
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        BigDecimal price,
        ParcelRequestStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        boolean canReview,
        ReviewResponse myReview
) {
}
