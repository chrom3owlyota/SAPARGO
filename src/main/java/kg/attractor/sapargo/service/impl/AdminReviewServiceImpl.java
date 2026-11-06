package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AdminReviewDetailsResponse;
import kg.attractor.sapargo.dto.AdminReviewResponse;
import kg.attractor.sapargo.dto.AdminReviewUserResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.AdminAction;
import kg.attractor.sapargo.models.Review;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.ReviewStatus;
import kg.attractor.sapargo.repository.ReviewRepository;
import kg.attractor.sapargo.service.AdminActionService;
import kg.attractor.sapargo.service.AdminReviewService;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.toPage;
import static kg.attractor.sapargo.service.impl.OfferMapper.toSummary;

@Service
@Transactional(readOnly = true)
public class AdminReviewServiceImpl implements AdminReviewService {
    private final ReviewRepository reviews;
    private final AdminActionService actions;
    private final NotificationService notifications;
    private final UserService users;

    public AdminReviewServiceImpl(ReviewRepository reviews, AdminActionService actions,
                                  NotificationService notifications, UserService users) {
        this.reviews = reviews;
        this.actions = actions;
        this.notifications = notifications;
        this.users = users;
    }

    @Override
    public PageResponse<AdminReviewResponse> search(UUID authorId, UUID recipientId, Integer rating,
                                                    ReviewStatus status, int page, int size) {
        var pageable = pageRequest(page, size);
        if (rating != null && (rating < 1 || rating > 5)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        Specification<Review> filter = Specification.unrestricted();
        if (authorId != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("author").get("id"), authorId));
        if (recipientId != null) {
            filter = filter.and((root, query, cb) -> cb.equal(root.get("recipient").get("id"), recipientId));
        }
        if (rating != null) filter = filter.and((root, query, cb) -> cb.equal(root.get("rating"), rating.shortValue()));
        if (status == ReviewStatus.PUBLISHED) filter = filter.and((root, query, cb) -> cb.isNull(root.get("hiddenAt")));
        if (status == ReviewStatus.HIDDEN) filter = filter.and((root, query, cb) -> cb.isNotNull(root.get("hiddenAt")));
        return toPage(reviews.findAll(filter, pageable), AdminReviewServiceImpl::response);
    }

    @Override
    public AdminReviewDetailsResponse findById(UUID id) {
        return details(reviews.findById(id).orElseThrow(OfferMapper::notFound));
    }

    @Override
    @Transactional
    public AdminReviewDetailsResponse hide(UUID id, ReasonRequest request) {
        User admin = users.getCurrentUser();
        Review review = reviews.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        if (review.getHiddenAt() != null) return details(review);

        review.setHiddenAt(OffsetDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS));
        review.setHiddenBy(admin);
        review.setHiddenReason(request.reason().trim());
        reviews.flush();

        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("status", Map.of("from", ReviewStatus.PUBLISHED, "to", ReviewStatus.HIDDEN));
        changes.put("recipientId", review.getRecipient().getId());
        changes.put("rating", review.getRating());
        AdminAction action = actions.record(admin, AdminActionType.REVIEW_HIDDEN, AdminTargetType.REVIEW, null,
                review.getId(), review.getAuthor().getId(), review.getHiddenReason(), changes);
        notifications.reviewHidden(review.getAuthor(), action, "/user.html?id=" + review.getRecipient().getId());
        return details(review);
    }

    private AdminReviewDetailsResponse details(Review review) {
        return new AdminReviewDetailsResponse(response(review),
                actions.forTarget(AdminTargetType.REVIEW, null, review.getId()));
    }

    private static AdminReviewResponse response(Review review) {
        OrderType orderType;
        UUID orderId;
        if (review.getPassengerRequest() != null) {
            orderType = OrderType.PASSENGER;
            orderId = review.getPassengerRequest().getId();
        } else if (review.getParcelRequest() != null) {
            orderType = OrderType.PARCEL;
            orderId = review.getParcelRequest().getId();
        } else if (review.getCargoRequest() != null) {
            orderType = review.getCargoRequest().getRequestType() == CargoRequestKind.ANIMALS
                    ? OrderType.ANIMALS : OrderType.CARGO;
            orderId = review.getCargoRequest().getId();
        } else if (review.getFreeTransportRequest() != null) {
            orderType = OrderType.FREE_TRANSPORT;
            orderId = review.getFreeTransportRequest().getId();
        } else if (review.getParcelOrder() != null) {
            orderType = OrderType.PARCEL_ORDER;
            orderId = review.getParcelOrder().getId();
        } else if (review.getRideRequest() != null) {
            orderType = OrderType.RIDE;
            orderId = review.getRideRequest().getId();
        } else {
            orderType = null;
            orderId = null;
        }
        return new AdminReviewResponse(review.getId(), user(review.getAuthor()), user(review.getRecipient()),
                review.getRating(), review.getText(), toBishkek(review.getCreatedAt()),
                review.getHiddenAt() == null ? ReviewStatus.PUBLISHED : ReviewStatus.HIDDEN,
                toBishkek(review.getHiddenAt()), review.getHiddenBy() == null ? null : toSummary(review.getHiddenBy()),
                review.getHiddenReason(), orderType, orderId);
    }

    private static AdminReviewUserResponse user(User user) {
        return new AdminReviewUserResponse(user.getId(), user.getName(), user.getEmail());
    }
}
