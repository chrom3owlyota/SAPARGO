package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.BodyType;
import kg.attractor.sapargo.models.enums.VehicleType;

import java.math.BigDecimal;
import java.util.UUID;

public record PublicVehicleResponse(
        UUID id,
        VehicleType type,
        String brand,
        String model,
        String color,
        int passengerCapacity,
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        BigDecimal loadCapacityKg,
        BodyType bodyType,
        boolean supportsAnimalTransport
) {
        public PublicVehicleResponse(UUID id, VehicleType type, String brand, String model, String color,
                                     int passengerCapacity, BigDecimal loadCapacityKg, BodyType bodyType) {
                this(id, type, brand, model, color, passengerCapacity, loadCapacityKg, bodyType, false);
        }
}