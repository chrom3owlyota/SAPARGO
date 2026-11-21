package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.Notification;
import kg.attractor.sapargo.models.enums.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    @EntityGraph(attributePaths = {"cargoRequest", "cargoOffer", "cargoOffer.vehicle", "cargoOffer.vehicle.owner", "adminAction", "restriction"})
    Page<Notification> findByRecipient_Id(UUID recipientId, Pageable pageable);

    @EntityGraph(attributePaths = {"cargoRequest", "cargoOffer", "cargoOffer.vehicle", "cargoOffer.vehicle.owner", "adminAction", "restriction"})
    Page<Notification> findByRecipient_IdAndTypeIn(UUID recipientId, Collection<NotificationType> types, Pageable pageable);

    interface TypeCount {
        NotificationType getType();
        long getTotal();
    }

    @Query("select n.type as type, count(n) as total from Notification n where n.recipient.id = :recipientId group by n.type")
    List<TypeCount> countTypes(@Param("recipientId") UUID recipientId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Notification n set n.readAt = :readAt where n.recipient.id = :recipientId and n.readAt is null")
    int markAllRead(@Param("recipientId") UUID recipientId, @Param("readAt") OffsetDateTime readAt);

    @EntityGraph(attributePaths = {"cargoRequest", "cargoOffer", "cargoOffer.vehicle", "cargoOffer.vehicle.owner", "adminAction", "restriction"})
    Optional<Notification> findByIdAndRecipient_Id(UUID id, UUID recipientId);

    boolean existsByEventKey(String eventKey);

    long countByRecipient_IdAndReadAtIsNull(UUID recipientId);

    boolean existsByRecipient_IdAndTypeAndCargoOffer_Id(UUID recipientId, NotificationType type, UUID cargoOfferId);

    boolean existsByRecipient_IdAndAdminAction_Id(UUID recipientId, UUID adminActionId);
}
