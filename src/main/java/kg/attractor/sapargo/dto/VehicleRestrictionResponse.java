package kg.attractor.sapargo.dto;

import java.time.OffsetDateTime;

public record VehicleRestrictionResponse(
        String reason,
        OffsetDateTime restrictedAt
) {
}
