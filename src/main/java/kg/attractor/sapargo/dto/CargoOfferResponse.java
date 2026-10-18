package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.CargoOfferStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record CargoOfferResponse(
        UUID id,
        UUID cargoRequestId,
        UserSummaryResponse driver,
        PublicVehicleResponse vehicle,
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        BigDecimal price,
        String comment,
        CargoOfferStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        boolean canReview,
        ReviewResponse myReview
) {
}
