package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.RoleName;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdminUserResponse(
        UUID id,
        String name,
        String email,
        String phone,
        List<RoleName> roles,
        String language,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        VehicleResponse vehicle
) {
}
