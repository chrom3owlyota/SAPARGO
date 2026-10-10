package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.TripStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TripResponse(
        UUID id,
        UUID driverId,
        UUID vehicleId,
        LocationResponse from,
        LocationResponse to,
        OffsetDateTime departureAt,
        int offeredSeats,
        boolean allowsParcels,
        boolean allowsBaggage,
        String comment,
        BigDecimal pricePerPassenger,
        TripStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}