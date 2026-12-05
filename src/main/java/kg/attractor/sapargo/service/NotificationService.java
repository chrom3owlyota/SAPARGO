package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.NotificationResponse;
import kg.attractor.sapargo.dto.NotificationSummaryResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.UnreadCountResponse;
import kg.attractor.sapargo.models.AdminAction;
import kg.attractor.sapargo.models.CargoOffer;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.UserRestriction;
import kg.attractor.sapargo.models.enums.NotificationType;
import kg.attractor.sapargo.models.enums.NotificationCategory;
import kg.attractor.sapargo.models.enums.NotificationRole;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface NotificationService {
    void send(User recipient, User actor, NotificationType type, String targetType,
              UUID targetId, String link, String reasonCode);

    void cargoOfferReceived(CargoOffer offer);
    void cargoOfferAccepted(CargoOffer offer);
    void cargoOfferNotSelected(CargoOffer offer);

    void accountRestricted(UserRestriction restriction, AdminAction action);

    void vehicleRestricted(User owner, AdminAction action);

    void vehicleRestrictionLifted(User owner, AdminAction action);

    void accountRestrictionLifted(UserRestriction restriction, AdminAction action);

    void listingRemoved(User author, AdminAction action, String link);

    void complaintResolved(User author, AdminAction action);

    void orderCancelledByAdmin(Collection<User> participants, AdminAction action, String link);

    void reviewHidden(User author, AdminAction action, String link);
    PageResponse<NotificationResponse> findMine(int page, int size);
    PageResponse<NotificationResponse> findMine(int page, int size, NotificationCategory category);
    PageResponse<NotificationResponse> findMine(int page, int size, NotificationCategory category, NotificationRole role);
    List<NotificationResponse> actionable(NotificationCategory category, NotificationRole role);
    NotificationSummaryResponse summary();
    NotificationSummaryResponse summary(NotificationRole role);
    void markAllRead(NotificationRole role);
    UnreadCountResponse unreadCount();
    UnreadCountResponse unreadCount(NotificationRole role);
    NotificationResponse markRead(UUID id);
    NotificationResponse markRead(UUID id, NotificationRole role);
}
