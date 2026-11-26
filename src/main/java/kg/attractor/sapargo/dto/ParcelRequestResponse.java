package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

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
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING)
        BigDecimal price,
        ParcelRequestStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        boolean canReview,
        ReviewResponse myReview,
        ItemSize size
) {
    public ParcelRequestResponse(UUID id, String publicId, UUID tripId, UserSummaryResponse sender, String description, BigDecimal price, ParcelRequestStatus status, OffsetDateTime createdAt, OffsetDateTime updatedAt, boolean canReview, ReviewResponse myReview) {
        this(id, publicId, tripId, sender, description, price, status, createdAt, updatedAt, canReview, myReview, null);
    }

}
