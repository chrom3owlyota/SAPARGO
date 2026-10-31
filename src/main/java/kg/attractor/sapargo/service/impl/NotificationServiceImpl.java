package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.NotificationResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.UnreadCountResponse;
import kg.attractor.sapargo.models.CargoOffer;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.Notification;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.NotificationType;
import kg.attractor.sapargo.repository.NotificationRepository;
import kg.attractor.sapargo.service.NotificationService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

import static kg.attractor.sapargo.service.impl.OfferMapper.money;
import static kg.attractor.sapargo.service.impl.OfferMapper.pageRequest;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.toPage;

@Service
@Transactional(readOnly = true)
public class NotificationServiceImpl implements NotificationService {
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
    public PageResponse<NotificationResponse> findMine(int page, int size) {
        UUID userId = users.getCurrentUser().getId();
        return toPage(notifications.findByRecipient_Id(userId, pageRequest(page, size)), NotificationServiceImpl::response);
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
            notification.setReadAt(OffsetDateTime.now(clock));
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

    private static NotificationResponse response(Notification notification) {
        CargoRequest cargo = notification.getCargoRequest();
        CargoOffer offer = notification.getCargoOffer();
        return new NotificationResponse(notification.getId(), notification.getType(), notification.getReadAt() != null,
                toBishkek(notification.getReadAt()), toBishkek(notification.getCreatedAt()),
                cargo.getId(), offer.getId(), cargo.getCargoType(), place(cargo.getFrom()), place(cargo.getTo()),
                money(offer.getPrice()), offer.getVehicle().getOwner().getName(),
                "/details.html?type=cargo&id=" + cargo.getId());
    }

    private static String place(Location location) {
        String name = location.getLocalityName();
        return name == null || name.isBlank() ? location.getLabel() : name;
    }
}
