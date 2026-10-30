package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.VehicleType;
import java.util.UUID;

public record PublicUserVehicleResponse(
        UUID id,
        VehicleType type,
        String brand
) {}
