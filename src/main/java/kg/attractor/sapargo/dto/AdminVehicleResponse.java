package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.BodyType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminVehicleResponse(
        UUID id,
        String type,
        String brand,
        String model,
        String licensePlate,
        String color,
        int passengerCapacity,
        BigDecimal loadCapacityKg,
        BodyType bodyType,
        boolean supportsAnimalTransport,
        Owner owner,
        boolean restricted,
        OffsetDateTime restrictedAt,
        String restrictionReason,
        UserSummaryResponse restrictedBy,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public record Owner(UUID id, String name, String email, String phone) {
    }
}
