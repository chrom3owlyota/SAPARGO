package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.NotificationResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.UnreadCountResponse;
import kg.attractor.sapargo.models.CargoOffer;

import java.util.UUID;

public interface NotificationService {
    void cargoOfferReceived(CargoOffer offer);
    void cargoOfferAccepted(CargoOffer offer);
    void cargoOfferNotSelected(CargoOffer offer);
    PageResponse<NotificationResponse> findMine(int page, int size);
    UnreadCountResponse unreadCount();
    NotificationResponse markRead(UUID id);
}
