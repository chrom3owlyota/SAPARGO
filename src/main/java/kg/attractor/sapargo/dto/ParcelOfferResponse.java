package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.ParcelOfferStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ParcelOfferResponse(
        UUID id,
        UUID parcelOrderId,
        UserSummaryResponse driver,
        PublicVehicleResponse vehicle,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price,
        OffsetDateTime pickupAt,
        String comment,
        ParcelOfferStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
