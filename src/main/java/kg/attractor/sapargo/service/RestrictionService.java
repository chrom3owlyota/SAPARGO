package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.RestrictionResponse;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.UserRestriction;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface RestrictionService {
    void requireCanAct(User user);

    void requireAvailable(User counterparty);

    void requireDriverAvailable(User driver);

    boolean isRestricted(UUID userId);

    Set<UUID> restrictedAmong(Collection<UUID> userIds);

    List<UserRestriction> active(UUID userId);

    Optional<UserRestriction> activeLogin(UUID userId);

    RestrictionResponse current(UUID userId);

    RestrictionResponse toResponse(UserRestriction restriction);
}
