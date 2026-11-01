package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import kg.attractor.sapargo.models.enums.RestrictionStatus;
import kg.attractor.sapargo.models.enums.RestrictionType;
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
@Table(name = "user_restrictions")
public class UserRestriction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RestrictionType type;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(name = "ends_at")
    private OffsetDateTime endsAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_id", nullable = false)
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "lifted_at")
    private OffsetDateTime liftedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lifted_by_id")
    private User liftedBy;

    @Column(name = "lift_reason", length = 1000)
    private String liftReason;

    public RestrictionStatus statusAt(OffsetDateTime now) {
        if (liftedBy != null) return RestrictionStatus.LIFTED;
        if (liftedAt != null || endsAt != null && !endsAt.isAfter(now)) return RestrictionStatus.EXPIRED;
        return RestrictionStatus.ACTIVE;
    }
}
