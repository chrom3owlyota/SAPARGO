package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.RoleName;

import java.util.List;
import java.util.UUID;

public record AccountResponse(
        UUID id,
        String name,
        String email,
        String phone,
        List<RoleName> roles,
        String language,
        VehicleResponse vehicle,
        RestrictionResponse restriction,
        VehicleRestrictionResponse vehicleRestriction
) {}
