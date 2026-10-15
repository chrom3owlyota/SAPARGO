package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.VehicleType;

public record PublicUserVehicleResponse(
        VehicleType type,
        String brand
) {}
