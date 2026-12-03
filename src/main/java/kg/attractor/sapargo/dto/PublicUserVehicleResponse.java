package kg.attractor.sapargo.dto;

import java.util.UUID;

public record PublicUserVehicleResponse(
        UUID id,
        String type,
        String brand
) {}
