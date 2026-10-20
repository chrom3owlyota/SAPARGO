package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.RideOfferStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record RideOfferResponse(
        UUID id,
        UUID rideRequestId,
        UserSummaryResponse driver,
        PublicVehicleResponse vehicle,
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        BigDecimal price,
        String comment,
        RideOfferStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
