package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.*;
import kg.attractor.sapargo.models.enums.BodyType;
import kg.attractor.sapargo.models.enums.VehicleType;

import java.math.BigDecimal;

public record VehicleRequest(
        @NotNull VehicleType type,
        @NotBlank @Size(max = 100) String brand,
        @NotBlank @Size(max = 100) String model,
        @NotBlank @Size(max = 20) String licensePlate,
        @NotBlank @Size(max = 100) String color,
        @Min(0) @Max(60) int passengerCapacity,
        @DecimalMin(value = "0.001") @Digits(integer = 9, fraction = 3) BigDecimal loadCapacityKg,
        BodyType bodyType,
        Boolean supportsAnimalTransport
) {
    public VehicleRequest {
        supportsAnimalTransport = Boolean.TRUE.equals(supportsAnimalTransport);
    }

    public VehicleRequest(
            VehicleType type,
            String brand,
            String model,
            String licensePlate,
            String color,
            int passengerCapacity,
            BigDecimal loadCapacityKg,
            BodyType bodyType
    ) {
        this(
                type, brand, model, licensePlate, color,
                passengerCapacity, loadCapacityKg, bodyType, false
        );
    }
}
