package kg.attractor.sapargo.dto;

import java.util.List;

public record AdminUserRestrictionsResponse(
        List<AdminRestrictionResponse> active,
        List<AdminRestrictionResponse> history
) {
}
