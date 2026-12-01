package kg.attractor.sapargo.models.enums;

import java.util.Set;

public enum NotificationCategory {
    ALL(Set.of()),
    REQUESTS(Set.of(NotificationType.REQUEST_RECEIVED, NotificationType.PRICE_OFFERED,
            NotificationType.REQUEST_ACCEPTED, NotificationType.REQUEST_REJECTED, NotificationType.REQUEST_CLOSED)),
    OFFERS(Set.of(NotificationType.CARGO_OFFER_RECEIVED, NotificationType.CARGO_OFFER_ACCEPTED,
            NotificationType.CARGO_OFFER_NOT_SELECTED, NotificationType.OFFER_RECEIVED,
            NotificationType.OFFER_ACCEPTED, NotificationType.OFFER_NOT_SELECTED, NotificationType.OFFER_REJECTED)),
    TRANSPORT(Set.of(NotificationType.ORDER_CANCELLED, NotificationType.ORDER_COMPLETED,
            NotificationType.ORDER_CANCELLED_BY_ADMIN));

    private final Set<NotificationType> types;

    NotificationCategory(Set<NotificationType> types) {
        this.types = types;
    }

    public Set<NotificationType> getTypes() {
        return types;
    }
}
