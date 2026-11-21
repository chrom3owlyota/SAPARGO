package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.NotificationResponse;
import kg.attractor.sapargo.dto.NotificationSummaryResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.UnreadCountResponse;
import kg.attractor.sapargo.models.AdminAction;
import kg.attractor.sapargo.models.CargoOffer;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.Notification;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.UserRestriction;
import kg.attractor.sapargo.models.enums.NotificationType;
import kg.attractor.sapargo.models.enums.NotificationCategory;
import kg.attractor.sapargo.repository.NotificationRepository;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.EnumMap;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.money;
import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.toPage;

@Service
@Transactional(readOnly = true)
public class NotificationServiceImpl implements NotificationService {
    private static final String PROFILE_LINK = "/profile.html";

    private final NotificationRepository notifications;
    private final UserService users;
    private final Clock clock;

    @Autowired
    public NotificationServiceImpl(NotificationRepository notifications, UserService users) {
        this(notifications, users, Clock.systemUTC());
    }

    NotificationServiceImpl(NotificationRepository notifications, UserService users, Clock clock) {
        this.notifications = notifications;
        this.users = users;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void send(User recipient, User actor, NotificationType type, String targetType,
                     UUID targetId, String link, String reasonCode) {
        if (recipient == null || targetId == null || targetType == null || link == null) {
            throw new IllegalArgumentException("notification target required");
        }
        if (actor != null && recipient.getId().equals(actor.getId())) return;
        String eventKey = recipient.getId() + ":" + type + ":" + targetType + ":" + targetId;
        if (notifications.existsByEventKey(eventKey)) return;
        Notification notification = new Notification();
        notification.setEventKey(eventKey);
        notification.setRecipient(recipient);
        notification.setType(type);
        notification.setTargetType(targetType);
        notification.setTargetId(targetId);
        notification.setLink(link);
        notification.setReasonCode(reasonCode);
        notifications.save(notification);
    }

    @Override
    @Transactional
    public void cargoOfferReceived(CargoOffer offer) {
        create(offer.getCargoRequest().getClient(), NotificationType.CARGO_OFFER_RECEIVED, offer);
    }

    @Override
    @Transactional
    public void cargoOfferAccepted(CargoOffer offer) {
        create(offer.getVehicle().getOwner(), NotificationType.CARGO_OFFER_ACCEPTED, offer);
    }

    @Override
    @Transactional
    public void cargoOfferNotSelected(CargoOffer offer) {
        create(offer.getVehicle().getOwner(), NotificationType.CARGO_OFFER_NOT_SELECTED, offer);
    }

    @Override
    @Transactional
    public void accountRestricted(UserRestriction restriction, AdminAction action) {
        createModeration(restriction.getUser(), NotificationType.ACCOUNT_RESTRICTED, action, restriction, PROFILE_LINK);
    }

    @Override
    @Transactional
    public void accountRestrictionLifted(UserRestriction restriction, AdminAction action) {
        createModeration(restriction.getUser(), NotificationType.ACCOUNT_RESTRICTION_LIFTED, action, restriction,
                PROFILE_LINK);
    }

    @Override
    @Transactional
    public void complaintResolved(User author, AdminAction action) {
        createModeration(author, NotificationType.COMPLAINT_RESOLVED, action, null,
                "/complaints.html?id=" + action.getTargetId());
    }

    @Override
    @Transactional
    public void listingRemoved(User author, AdminAction action, String link) {
        createModeration(author, NotificationType.LISTING_REMOVED, action, null, link);
    }

    @Override
    @Transactional
    public void orderCancelledByAdmin(Collection<User> participants, AdminAction action, String link) {
        participants.forEach(user -> createModeration(user, NotificationType.ORDER_CANCELLED_BY_ADMIN, action, null, link));
    }

    @Override
    @Transactional
    public void reviewHidden(User author, AdminAction action, String link) {
        createModeration(author, NotificationType.REVIEW_HIDDEN, action, null, link);
    }

    @Override
    public PageResponse<NotificationResponse> findMine(int page, int size) {
        return findMine(page, size, NotificationCategory.ALL);
    }

    @Override
    public PageResponse<NotificationResponse> findMine(int page, int size, NotificationCategory category) {
        UUID userId = users.getCurrentUser().getId();
        var pageable = pageRequest(page, size);
        return toPage(category == NotificationCategory.ALL
                ? notifications.findByRecipient_Id(userId, pageable)
                : notifications.findByRecipient_IdAndTypeIn(userId, category.getTypes(), pageable),
                NotificationServiceImpl::response);
    }

    @Override
    public NotificationSummaryResponse summary() {
        UUID userId = users.getCurrentUser().getId();
        var counts = new EnumMap<NotificationCategory, Long>(NotificationCategory.class);
        for (var category : NotificationCategory.values()) counts.put(category, 0L);
        for (var row : notifications.countTypes(userId)) {
            counts.merge(NotificationCategory.ALL, row.getTotal(), Long::sum);
            for (var category : NotificationCategory.values()) {
                if (category.getTypes().contains(row.getType())) counts.merge(category, row.getTotal(), Long::sum);
            }
        }
        return new NotificationSummaryResponse(counts, notifications.countByRecipient_IdAndReadAtIsNull(userId));
    }

    @Override
    @Transactional
    public void markAllRead() {
        notifications.markAllRead(users.getCurrentUser().getId(), OffsetDateTime.now(clock));
    }

    @Override
    public UnreadCountResponse unreadCount() {
        return new UnreadCountResponse(notifications.countByRecipient_IdAndReadAtIsNull(users.getCurrentUser().getId()));
    }

    @Override
    @Transactional
    public NotificationResponse markRead(UUID id) {
        UUID userId = users.getCurrentUser().getId();
        Notification notification = notifications.findByIdAndRecipient_Id(id, userId).orElseThrow(OfferMapper::notFound);
        if (notification.getReadAt() == null) {
            notification.setReadAt(OffsetDateTime.now(clock).truncatedTo(java.time.temporal.ChronoUnit.MICROS));
            notifications.flush();
        }
        return response(notification);
    }

    private void create(User recipient, NotificationType type, CargoOffer offer) {
        if (notifications.existsByRecipient_IdAndTypeAndCargoOffer_Id(recipient.getId(), type, offer.getId())) return;
        Notification notification = new Notification();
        notification.setRecipient(recipient);
        notification.setType(type);
        notification.setCargoRequest(offer.getCargoRequest());
        notification.setCargoOffer(offer);
        notifications.save(notification);
    }

    private void createModeration(User recipient, NotificationType type, AdminAction action,
                                  UserRestriction restriction, String link) {
        if (notifications.existsByRecipient_IdAndAdminAction_Id(recipient.getId(), action.getId())) return;
        Notification notification = new Notification();
        notification.setRecipient(recipient);
        notification.setType(type);
        notification.setAdminAction(action);
        notification.setRestriction(restriction);
        notification.setLink(link);
        notifications.save(notification);
    }

    private static NotificationResponse response(Notification notification) {
        AdminAction action = notification.getAdminAction();
        if (action != null) {
            UserRestriction restriction = notification.getRestriction();
            return new NotificationResponse(notification.getId(), notification.getType(),
                    notification.getReadAt() != null, toBishkek(notification.getReadAt()),
                    toBishkek(notification.getCreatedAt()), null, null, null, null, null, null, null, action.getReason(),
                    restriction == null ? null : restriction.getType(),
                    restriction == null ? null : toBishkek(restriction.getEndsAt()),
                    restriction == null ? targetType(action) : null,
                    restriction == null ? action.getTargetId() : null, notification.getLink());
        }
        if (notification.getTargetId() != null) {
            return new NotificationResponse(notification.getId(), notification.getType(),
                    notification.getReadAt() != null, toBishkek(notification.getReadAt()),
                    toBishkek(notification.getCreatedAt()), null, null, null, null, null,
                    null, null, notification.getReasonCode(), null, null,
                    notification.getTargetType(), notification.getTargetId(), notification.getLink());
        }
        CargoRequest cargo = notification.getCargoRequest();
        CargoOffer offer = notification.getCargoOffer();
        return new NotificationResponse(notification.getId(), notification.getType(), notification.getReadAt() != null,
                toBishkek(notification.getReadAt()), toBishkek(notification.getCreatedAt()),
                cargo.getId(), offer.getId(), cargo.getRequestType() == kg.attractor.sapargo.models.enums.CargoRequestKind.ANIMALS ? "ANIMALS" : cargo.getCargoType(), place(cargo.getFrom()), place(cargo.getTo()),
                money(offer.getPrice()), offer.getVehicle().getOwner().getName(), null, null, null, null, null,
                "/details.html?type=cargo&id=" + cargo.getId());
    }

    private static String targetType(AdminAction action) {
        return action.getTargetKind() != null ? action.getTargetKind() : action.getTargetType().name();
    }

    private static String place(Location location) {
        String name = location.getLocalityName();
        return name == null || name.isBlank() ? location.getLabel() : name;
    }
}
