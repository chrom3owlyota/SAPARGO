package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.CancellationRulesResponse;
import kg.attractor.sapargo.dto.CancellationStatsResponse;
import kg.attractor.sapargo.models.CancellationReview;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.CancellationKind;
import kg.attractor.sapargo.models.enums.CancellationReviewStatus;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.CancellationReviewRepository;
import kg.attractor.sapargo.repository.CancellationStatsRepository;
import kg.attractor.sapargo.repository.OrderCancellationRepository;
import kg.attractor.sapargo.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class CancellationService {
    public static final String PARTICIPANT_CANCELLED = "PARTICIPANT_CANCELLED";
    public static final String PUBLICATION_CANCELLED = "PUBLICATION_CANCELLED";

    private final CancellationStatsRepository stats;
    private final OrderCancellationRepository cancellations;
    private final CancellationReviewRepository reviews;
    private final UserService users;
    private final CancellationPolicy policy;
    private final Clock clock;

    @Autowired
    public CancellationService(CancellationStatsRepository stats, OrderCancellationRepository cancellations,
                               CancellationReviewRepository reviews, UserService users, CancellationPolicy policy) {
        this(stats, cancellations, reviews, users, policy, Clock.systemUTC());
    }

    CancellationService(CancellationStatsRepository stats, OrderCancellationRepository cancellations,
                        CancellationReviewRepository reviews, UserService users, CancellationPolicy policy,
                        Clock clock) {
        this.stats = stats;
        this.cancellations = cancellations;
        this.reviews = reviews;
        this.users = users;
        this.policy = policy;
        this.clock = clock;
    }

    @Transactional
    public void recordUser(OrderType type, UUID orderId, User initiator, RoleName role, String reason) {
        if (type == null || orderId == null || initiator == null) return;
        if (role != RoleName.CLIENT && role != RoleName.DRIVER) return;
        User user = users.findByIdForUpdate(initiator.getId());
        OffsetDateTime now = now();
        if (!stats.insert(type, orderId, initiator.getId(), role, CancellationKind.USER, reason, now)) return;
        evaluateLocked(user, role, now);
    }

    @Transactional
    public void recordAdmin(OrderType type, UUID orderId, User admin, String reason) {
        if (type == null || orderId == null) return;
        stats.insert(type, orderId, admin == null ? null : admin.getId(), null, CancellationKind.ADMIN, reason, now());
    }

    @Transactional
    public Optional<CancellationReview> evaluate(UUID userId, RoleName role) {
        return evaluateLocked(users.findByIdForUpdate(userId), role, now());
    }

    private Optional<CancellationReview> evaluateLocked(User user, RoleName role, OffsetDateTime now) {
        UUID userId = user.getId();
        Optional<CancellationReview> open = reviews.findFirstByUser_IdAndStatus(userId, CancellationReviewStatus.OPEN);
        if (open.isPresent()) {
            refresh(open.get(), now);
            return open;
        }
        OffsetDateTime from = windowStart(userId, now);
        CancellationStatsResponse current = stats(userId, role, from, now);
        if (!current.thresholdExceeded()) return Optional.empty();
        CancellationReview review = new CancellationReview();
        review.setUser(user);
        review.setRole(role);
        review.setStatus(CancellationReviewStatus.OPEN);
        review.setPeriodFrom(from);
        apply(review, current, now);
        return Optional.of(reviews.save(review));
    }

    void refresh(CancellationReview review, OffsetDateTime now) {
        apply(review, stats(review.getUser().getId(), review.getRole(), review.getPeriodFrom(), now), now);
    }

    public OffsetDateTime windowStart(UUID userId, OffsetDateTime now) {
        OffsetDateTime start = now.minus(policy.period());
        return reviews.findFirstByUser_IdAndStatusOrderByDecidedAtDesc(userId, CancellationReviewStatus.CLOSED)
                .map(CancellationReview::getDecidedAt)
                .map(decision -> decision.plus(1, ChronoUnit.MICROS))
                .filter(start::isBefore)
                .orElse(start);
    }

    public CancellationStatsResponse stats(UUID userId, RoleName role, OffsetDateTime from, OffsetDateTime to) {
        long agreed = stats.agreedOrders(userId, role, from, to);
        long cancelled = cancellations.countCounted(userId, role, CancellationKind.USER, from, to);
        return new CancellationStatsResponse(role, agreed, cancelled, CancellationPolicy.share(agreed, cancelled),
                policy.exceeds(agreed, cancelled));
    }

    public CancellationRulesResponse rules() {
        return new CancellationRulesResponse(policy.periodDays(), policy.countThreshold(), policy.sharePercent(),
                policy.shareMinOrders());
    }

    public OffsetDateTime now() {
        return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    public OffsetDateTime periodStart(OffsetDateTime now) {
        return now.minus(policy.period());
    }

    private static void apply(CancellationReview review, CancellationStatsResponse current, OffsetDateTime now) {
        review.setPeriodTo(now);
        review.setAgreedOrders((int) current.agreedOrders());
        review.setCancelledOrders((int) current.cancelledOrders());
    }
}