package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import kg.attractor.sapargo.models.enums.NotificationType;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private User recipient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private NotificationContext context;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private NotificationType type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cargo_request_id")
    private CargoRequest cargoRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cargo_offer_id")
    private CargoOffer cargoOffer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "admin_action_id")
    private AdminAction adminAction;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "restriction_id")
    private UserRestriction restriction;

    @Column(name = "event_key", unique = true, length = 200)
    private String eventKey;

    @Column(name = "target_type", length = 40)
    private String targetType;

    @Column(name = "target_id")
    private UUID targetId;

    @Column(name = "reason_code", length = 40)
    private String reasonCode;

    @Column(length = 300)
    private String link;

    @Column(name = "read_at")
    private OffsetDateTime readAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
