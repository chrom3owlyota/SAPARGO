package kg.attractor.sapargo.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record PublicUserResponse(
        UUID id,
        String name,
        OffsetDateTime registeredAt,
        PublicUserVehicleResponse vehicle,
        long completedTransports,
        BigDecimal rating,
        long reviewsCount
) {}
