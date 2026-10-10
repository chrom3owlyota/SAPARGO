package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.BodyType;
import kg.attractor.sapargo.models.enums.VehicleType;

import java.math.BigDecimal;
import java.util.UUID;

public record VehicleResponse(
        UUID id,
        VehicleType type,
        String brand,
        String model,
        String licensePlate,
        String color,
        int passengerCapacity,
        BigDecimal loadCapacityKg,
        BodyType bodyType
) {}
