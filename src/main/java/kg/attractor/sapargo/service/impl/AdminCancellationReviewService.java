package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.models.CancellationReview;
import kg.attractor.sapargo.models.OrderCancellation;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.CancellationDecision;
import kg.attractor.sapargo.models.enums.CancellationKind;
import kg.attractor.sapargo.models.enums.CancellationReviewStatus;
import kg.attractor.sapargo.models.enums.RestrictionType;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.CancellationReviewRepository;
import kg.attractor.sapargo.repository.OrderCancellationRepository;
import kg.attractor.sapargo.service.AdminRestrictionService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.*;

@Service
@Transactional(readOnly = true)
public class AdminCancellationReviewService {
    private final CancellationReviewRepository reviews;
    private final OrderCancellationRepository cancellations;
    private final CancellationService cancellationService;
    private final AdminRestrictionService restrictions;
    private final UserService users;

    public AdminCancellationReviewService(CancellationReviewRepository reviews,
                                          OrderCancellationRepository cancellations,
                                          CancellationService cancellationService,
                                          AdminRestrictionService restrictions, UserService users) {
        this.reviews = reviews;
        this.cancellations = cancellations;
        this.cancellationService = cancellationService;
        this.restrictions = restrictions;
        this.users = users;
    }

    public PageResponse<CancellationReviewSummaryResponse> search(CancellationReviewStatus status, int page, int size) {
        pageRequest(page, size);
        PageRequest pageable = PageRequest.of(page, size);
        Page<CancellationReview> result = status == null
                ? reviews.findAllByOrderByUpdatedAtDescIdDesc(pageable)
                : reviews.findByStatusOrderByUpdatedAtDescIdDesc(status, pageable);
        OffsetDateTime now = cancellationService.now();
        return toPage(result, review -> summary(review, live(review, now), now));
    }

    public CancellationReviewResponse findById(UUID id) {
        CancellationReview review = reviews.findDetailed(id).orElseThrow(OfferMapper::notFound);
        return details(review, cancellationService.now());
    }

    @Transactional
    public CancellationReviewResponse decide(UUID id, CancellationDecisionRequest request) {
        User admin = users.getCurrentUser();
        users.findByIdForUpdate(reviews.findUserId(id).orElseThrow(OfferMapper::notFound));
        CancellationReview review = reviews.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (review.getStatus() == CancellationReviewStatus.CLOSED) throw conflict("review_closed");
        OffsetDateTime now = cancellationService.now();
        cancellationService.refresh(review, now);
        String reason = request.reason().trim();
        if (request.decision() != CancellationDecision.NO_ACTION) {
            RestrictionType type = request.decision() == CancellationDecision.BLOCK
                    ? RestrictionType.LOGIN : RestrictionType.ACTIONS;
            AdminRestrictionResponse restriction = restrictions.restrict(review.getUser().getId(),
                    new RestrictionCreateRequest(type, reason, request.permanent(), request.endsAt()));
            review.setRestrictionId(restriction.id());
        }
        review.setStatus(CancellationReviewStatus.CLOSED);
        review.setDecision(request.decision());
        review.setDecisionReason(reason);
        review.setDecidedBy(admin);
        review.setDecidedAt(now);
        reviews.saveAndFlush(review);
        return details(review, now);
    }

    @Transactional
    public CancellationResponse excuse(UUID id, ReasonRequest request) {
        User admin = users.getCurrentUser();
        OrderCancellation cancellation = cancellations.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (cancellation.getKind() != CancellationKind.USER) throw conflict("invalid_state");
        if (!cancellation.isExcused()) {
            users.findByIdForUpdate(cancellation.getInitiator().getId());
            cancellation.setExcused(true);
            cancellation.setExcusedReason(request.reason().trim());
            cancellation.setExcusedBy(admin);
            cancellation.setExcusedAt(cancellationService.now());
            cancellations.saveAndFlush(cancellation);
            reviews.findFirstByUser_IdAndStatus(cancellation.getInitiator().getId(), CancellationReviewStatus.OPEN)
                    .ifPresent(review -> cancellationService.refresh(review, cancellationService.now()));
        }
        return cancellation(cancellation);
    }

    public UserCancellationStatsResponse forUser(UUID userId) {
        users.findById(userId);
        OffsetDateTime now = cancellationService.now();
        OffsetDateTime from = cancellationService.periodStart(now);
        List<CancellationStatsResponse> roles = List.of(
                cancellationService.stats(userId, RoleName.CLIENT, from, now),
                cancellationService.stats(userId, RoleName.DRIVER, from, now));
        UUID openReview = reviews.findFirstByUser_IdAndStatus(userId, CancellationReviewStatus.OPEN)
                .map(CancellationReview::getId).orElse(null);
        return new UserCancellationStatsResponse(cancellationService.rules(), toBishkek(from), toBishkek(now), roles,
                openReview);
    }

    private CancellationReviewResponse details(CancellationReview review, OffsetDateTime now) {
        CancellationStatsResponse current = live(review, now);
        UUID userId = review.getUser().getId();
        OffsetDateTime to = review.getStatus() == CancellationReviewStatus.OPEN ? now : review.getPeriodTo();
        List<CancellationResponse> items = cancellations.findInPeriod(userId, review.getRole(), CancellationKind.USER,
                review.getPeriodFrom(), to).stream().map(AdminCancellationReviewService::cancellation).toList();
        List<CancellationReviewSummaryResponse> previous = reviews
                .findByUser_IdAndStatusOrderByDecidedAtDesc(userId, CancellationReviewStatus.CLOSED).stream()
                .filter(entry -> !entry.getId().equals(review.getId()))
                .map(entry -> summary(entry, null, now)).toList();
        return new CancellationReviewResponse(summary(review, current, now), cancellationService.rules(), items, previous,
                restrictions.forUser(userId).active());
    }

    private CancellationStatsResponse live(CancellationReview review, OffsetDateTime now) {
        if (review.getStatus() != CancellationReviewStatus.OPEN) return null;
        return cancellationService.stats(review.getUser().getId(), review.getRole(), review.getPeriodFrom(), now);
    }

    private static CancellationReviewSummaryResponse summary(CancellationReview review, CancellationStatsResponse live,
                                                             OffsetDateTime now) {
        User user = review.getUser();
        long agreed = live == null ? review.getAgreedOrders() : live.agreedOrders();
        long cancelled = live == null ? review.getCancelledOrders() : live.cancelledOrders();
        return new CancellationReviewSummaryResponse(review.getId(),
                new CancellationUserResponse(user.getId(), user.getName(), user.getEmail(), user.getPhone()),
                review.getRole(), review.getStatus(), toBishkek(review.getPeriodFrom()),
                toBishkek(live == null ? review.getPeriodTo() : now),
                agreed, cancelled, CancellationPolicy.share(agreed, cancelled), review.getDecision(),
                review.getDecisionReason(), review.getDecidedBy() == null ? null : toSummary(review.getDecidedBy()),
                toBishkek(review.getDecidedAt()), review.getRestrictionId(), toBishkek(review.getCreatedAt()),
                toBishkek(review.getUpdatedAt()));
    }

    private static CancellationResponse cancellation(OrderCancellation cancellation) {
        return new CancellationResponse(cancellation.getId(), cancellation.getOrderType(), cancellation.getOrderId(),
                cancellation.getInitiatorRole(), cancellation.getReason(), toBishkek(cancellation.getCancelledAt()),
                cancellation.isExcused(), cancellation.getExcusedReason(),
                cancellation.getExcusedBy() == null ? null : toSummary(cancellation.getExcusedBy()),
                toBishkek(cancellation.getExcusedAt()));
    }
}