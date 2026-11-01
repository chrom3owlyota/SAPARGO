package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.AdminRestrictionResponse;
import kg.attractor.sapargo.dto.AdminUserRestrictionsResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.dto.RestrictionCreateRequest;
import kg.attractor.sapargo.models.UserRestriction;

import java.time.OffsetDateTime;
import java.util.UUID;

public interface AdminRestrictionService {
    AdminUserRestrictionsResponse forUser(UUID userId);

    AdminRestrictionResponse restrict(UUID userId, RestrictionCreateRequest request);

    AdminRestrictionResponse lift(UUID restrictionId, ReasonRequest request);

    AdminRestrictionResponse toResponse(UserRestriction restriction, OffsetDateTime now);
}
