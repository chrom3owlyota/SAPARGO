package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AdminRestrictionResponse;
import kg.attractor.sapargo.dto.AdminUserRestrictionsResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.dto.RestrictionCreateRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.AdminAction;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.UserRestriction;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import kg.attractor.sapargo.models.enums.RestrictionStatus;
import kg.attractor.sapargo.models.enums.RestrictionType;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.UserRestrictionRepository;
import kg.attractor.sapargo.service.AdminActionService;
import kg.attractor.sapargo.service.AdminRestrictionService;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.conflict;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.toSummary;

@Service
@Transactional(readOnly = true)
public class AdminRestrictionServiceImpl implements AdminRestrictionService {
    private final UserRestrictionRepository restrictions;
    private final UserRepository userRepository;
    private final UserService users;
    private final AdminActionService actions;
    private final NotificationService notifications;
    private final Clock clock;

    @Autowired
    public AdminRestrictionServiceImpl(UserRestrictionRepository restrictions, UserRepository userRepository,
                                       UserService users, AdminActionService actions,
                                       NotificationService notifications) {
        this(restrictions, userRepository, users, actions, notifications, Clock.systemUTC());
    }

    AdminRestrictionServiceImpl(UserRestrictionRepository restrictions, UserRepository userRepository,
                                UserService users, AdminActionService actions,
                                NotificationService notifications, Clock clock) {
        this.restrictions = restrictions;
        this.userRepository = userRepository;
        this.users = users;
        this.actions = actions;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Override
    public AdminUserRestrictionsResponse forUser(UUID userId) {
        userRepository.findById(userId).orElseThrow(OfferMapper::notFound);
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<AdminRestrictionResponse> history = restrictions.findByUser_IdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(restriction -> toResponse(restriction, now)).toList();
        List<AdminRestrictionResponse> active = history.stream()
                .filter(restriction -> restriction.status() == RestrictionStatus.ACTIVE).toList();
        return new AdminUserRestrictionsResponse(active, history);
    }

    @Override
    @Transactional
    public AdminRestrictionResponse restrict(UUID userId, RestrictionCreateRequest request) {
        User admin = users.getCurrentUser();
        User target = userRepository.findByIdForUpdate(userId).orElseThrow(OfferMapper::notFound);
        if (target.getRoles().stream().anyMatch(role -> role.getRoleName() == RoleName.ADMIN)) {
            throw conflict("cannot_restrict_admin");
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        validatePeriod(request, now);
        restrictions.findByUser_IdAndTypeAndLiftedAtIsNull(userId, request.type()).ifPresent(existing -> {
            if (existing.statusAt(now) == RestrictionStatus.ACTIVE) throw conflict("restriction_already_active");
            existing.setLiftedAt(existing.getEndsAt());
            restrictions.flush();
        });

        UserRestriction restriction = new UserRestriction();
        restriction.setUser(target);
        restriction.setType(request.type());
        restriction.setReason(request.reason().trim());
        restriction.setEndsAt(request.permanent() ? null : request.endsAt());
        restriction.setCreatedBy(admin);
        restrictions.saveAndFlush(restriction);
        if (request.type() == RestrictionType.LOGIN) {
            target.setSessionVersion(target.getSessionVersion() + 1);
            userRepository.flush();
        }

        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("restrictionId", restriction.getId());
        changes.put("type", restriction.getType());
        changes.put("permanent", restriction.getEndsAt() == null);
        changes.put("endsAt", toBishkek(restriction.getEndsAt()));
        AdminAction action = actions.record(admin, AdminActionType.RESTRICTION_APPLIED, AdminTargetType.RESTRICTION,
                null, restriction.getId(), target.getId(), restriction.getReason(), changes);
        notifications.accountRestricted(restriction, action);
        return toResponse(restriction, now);
    }

    @Override
    @Transactional
    public AdminRestrictionResponse lift(UUID restrictionId, ReasonRequest request) {
        User admin = users.getCurrentUser();
        UserRestriction restriction = restrictions.findByIdForUpdate(restrictionId).orElseThrow(OfferMapper::notFound);
        OffsetDateTime now = OffsetDateTime.now(clock);
        RestrictionStatus status = restriction.statusAt(now);
        if (status == RestrictionStatus.LIFTED) return toResponse(restriction, now);
        if (status == RestrictionStatus.EXPIRED) throw conflict("restriction_not_active");

        restriction.setLiftedAt(now);
        restriction.setLiftedBy(admin);
        restriction.setLiftReason(request.reason().trim());
        restrictions.flush();

        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("restrictionId", restriction.getId());
        changes.put("type", restriction.getType());
        changes.put("status", Map.of("from", RestrictionStatus.ACTIVE, "to", RestrictionStatus.LIFTED));
        AdminAction action = actions.record(admin, AdminActionType.RESTRICTION_LIFTED, AdminTargetType.RESTRICTION,
                null, restriction.getId(), restriction.getUser().getId(), restriction.getLiftReason(), changes);
        notifications.accountRestrictionLifted(restriction, action);
        return toResponse(restriction, now);
    }

    @Override
    public AdminRestrictionResponse toResponse(UserRestriction restriction, OffsetDateTime now) {
        return new AdminRestrictionResponse(restriction.getId(), restriction.getUser().getId(), restriction.getType(),
                restriction.statusAt(now), restriction.getReason(), restriction.getEndsAt() == null,
                toBishkek(restriction.getEndsAt()), toBishkek(restriction.getCreatedAt()),
                toSummary(restriction.getCreatedBy()), toBishkek(restriction.getLiftedAt()),
                restriction.getLiftedBy() == null ? null : toSummary(restriction.getLiftedBy()),
                restriction.getLiftReason());
    }

    private static void validatePeriod(RestrictionCreateRequest request, OffsetDateTime now) {
        OffsetDateTime endsAt = request.endsAt();
        String error = null;
        if (request.permanent()) {
            if (endsAt != null) error = "invalid";
        } else if (endsAt == null) {
            error = "required";
        } else if (!endsAt.getOffset().equals(ZoneOffset.ofHours(6))) {
            error = "invalid";
        } else if (!endsAt.isAfter(now)) {
            error = "must_be_future";
        }
        if (error != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("endsAt", error));
        }
    }
}
