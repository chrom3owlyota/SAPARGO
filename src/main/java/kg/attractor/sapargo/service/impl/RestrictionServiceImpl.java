package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.service.DriverBalanceService;

import kg.attractor.sapargo.dto.RestrictionResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.UserRestriction;
import kg.attractor.sapargo.models.enums.RestrictionType;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.UserRestrictionRepository;
import kg.attractor.sapargo.service.RestrictionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;

@Service
@Transactional(readOnly = true, noRollbackFor = ApiException.class)
public class RestrictionServiceImpl implements RestrictionService {
    private final UserRestrictionRepository restrictions;
    private final Clock clock;
    private final DriverBalanceService balances;

    @Autowired
    public RestrictionServiceImpl(UserRestrictionRepository restrictions,
                                  DriverBalanceService balances) {
        this(restrictions, balances, Clock.systemUTC());
    }

    RestrictionServiceImpl(UserRestrictionRepository restrictions,
                           DriverBalanceService balances, Clock clock) {
        this.restrictions = restrictions;
        this.clock = clock;
        this.balances = balances;
    }

    @Override
    public void requireCanAct(User user) {
        if (user.getRoles().stream().anyMatch(role -> role.getRoleName() == RoleName.ADMIN)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "forbidden");
        }
        strongest(active(user.getId())).ifPresent(restriction -> {
            throw new ApiException(HttpStatus.FORBIDDEN, "account_restricted", toResponse(restriction));
        });
    }

    @Override
    public void requireAvailable(User counterparty) {
        if (isRestricted(counterparty.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "counterparty_unavailable");
        }
    }

    @Override
    @Transactional(noRollbackFor = ApiException.class)
    public void requireDriverAvailable(User driver) {
        requireAvailable(driver);
        balances.requireAvailable(driver);
    }

    @Override
    public boolean isRestricted(UUID userId) {
        return !active(userId).isEmpty();
    }

    @Override
    public Set<UUID> restrictedAmong(Collection<UUID> userIds) {
        if (userIds.isEmpty()) return Set.of();
        return restrictions.findActiveByUsers(new HashSet<>(userIds), OffsetDateTime.now(clock)).stream()
                .map(restriction -> restriction.getUser().getId())
                .collect(Collectors.toSet());
    }

    @Override
    public List<UserRestriction> active(UUID userId) {
        return restrictions.findActive(userId, OffsetDateTime.now(clock));
    }

    @Override
    public Optional<UserRestriction> activeLogin(UUID userId) {
        return active(userId).stream().filter(restriction -> restriction.getType() == RestrictionType.LOGIN).findFirst();
    }

    @Override
    public RestrictionResponse current(UUID userId) {
        return strongest(active(userId)).map(this::toResponse).orElse(null);
    }

    @Override
    public RestrictionResponse toResponse(UserRestriction restriction) {
        return new RestrictionResponse(restriction.getType(), restriction.getReason(), restriction.getEndsAt() == null,
                toBishkek(restriction.getEndsAt()), toBishkek(restriction.getCreatedAt()));
    }

    private static Optional<UserRestriction> strongest(List<UserRestriction> active) {
        return active.stream().min(Comparator.comparing((UserRestriction restriction) ->
                restriction.getType() == RestrictionType.LOGIN ? 0 : 1));
    }
}
