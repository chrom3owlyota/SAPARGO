package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.Notification;
import kg.attractor.sapargo.models.enums.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    @EntityGraph(attributePaths = {"cargoRequest", "cargoOffer", "cargoOffer.vehicle", "cargoOffer.vehicle.owner", "adminAction", "restriction"})
    Page<Notification> findByRecipient_Id(UUID recipientId, Pageable pageable);

    @EntityGraph(attributePaths = {"cargoRequest", "cargoOffer", "cargoOffer.vehicle", "cargoOffer.vehicle.owner", "adminAction", "restriction"})
    Optional<Notification> findByIdAndRecipient_Id(UUID id, UUID recipientId);

    boolean existsByEventKey(String eventKey);

    long countByRecipient_IdAndReadAtIsNull(UUID recipientId);

    boolean existsByRecipient_IdAndTypeAndCargoOffer_Id(UUID recipientId, NotificationType type, UUID cargoOfferId);

    boolean existsByRecipient_IdAndAdminAction_Id(UUID recipientId, UUID adminActionId);
}
