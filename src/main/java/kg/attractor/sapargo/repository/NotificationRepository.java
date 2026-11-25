package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.models.Notification;
import kg.attractor.sapargo.models.enums.NotificationType;
import kg.attractor.sapargo.models.enums.NotificationRole;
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
    @EntityGraph(attributePaths = {"cargoRequest", "cargoOffer", "cargoOffer.vehicle", "cargoOffer.vehicle.owner", "adminAction", "restriction", "context"})
    Page<Notification> findByRecipient_Id(UUID recipientId, Pageable pageable);

    @EntityGraph(attributePaths = {"cargoRequest", "cargoOffer", "cargoOffer.vehicle", "cargoOffer.vehicle.owner", "adminAction", "restriction", "context"})
    Page<Notification> findByRecipient_IdAndTypeIn(UUID recipientId, Collection<NotificationType> types, Pageable pageable);

    interface TypeCount {
        NotificationType getType();
        long getTotal();
    }

    @Query("select n.type as type, count(n) as total from Notification n where n.recipient.id = :recipientId group by n.type")
    List<TypeCount> countTypes(@Param("recipientId") UUID recipientId);

    @EntityGraph(attributePaths = {"cargoRequest", "cargoOffer", "cargoOffer.vehicle", "cargoOffer.vehicle.owner", "adminAction", "restriction", "context"})
    Optional<Notification> findByIdAndRecipient_Id(UUID id, UUID recipientId);

    @EntityGraph(attributePaths = {"cargoRequest", "cargoOffer", "cargoOffer.vehicle", "cargoOffer.vehicle.owner", "adminAction", "restriction", "context"})
    @Query("""
            select n from Notification n where n.recipient.id = :recipientId
                and n.context.inboxRole = :role and n.type in :types
            """)
    Page<Notification> findForRole(UUID recipientId, NotificationRole role,
                                   Collection<NotificationType> types, Pageable pageable);

    @EntityGraph(attributePaths = {"cargoRequest", "cargoOffer", "cargoOffer.vehicle", "cargoOffer.vehicle.owner", "adminAction", "restriction", "context"})
    @Query("""
            select n from Notification n where n.recipient.id = :recipientId
                and n.context.inboxRole = :role and n.type in :types and n.context.actionUntil > :now
            order by n.createdAt desc, n.id desc
            """)
    List<Notification> findActionable(UUID recipientId, NotificationRole role,
                                      Collection<NotificationType> types, OffsetDateTime now);

    @Query("""
            select n.type as type, count(n) as total from Notification n
            where n.recipient.id = :recipientId and n.context.inboxRole = :role group by n.type
            """)
    List<TypeCount> countTypesForRole(UUID recipientId, NotificationRole role);

    long countByRecipient_IdAndContext_InboxRoleAndReadAtIsNull(UUID recipientId, NotificationRole role);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notification n set n.readAt = :readAt
            where n.recipient.id = :recipientId and n.readAt is null
                and n.id in (select c.id from NotificationContext c where c.id = n.id and c.inboxRole = :role)
            """)
    int markAllReadForRole(UUID recipientId, NotificationRole role, OffsetDateTime readAt);

    boolean existsByEventKey(String eventKey);

    long countByRecipient_IdAndReadAtIsNull(UUID recipientId);

    boolean existsByRecipient_IdAndTypeAndCargoOffer_Id(UUID recipientId, NotificationType type, UUID cargoOfferId);

    boolean existsByRecipient_IdAndAdminAction_Id(UUID recipientId, UUID adminActionId);
}
