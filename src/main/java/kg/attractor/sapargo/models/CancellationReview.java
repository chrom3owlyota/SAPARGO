package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import kg.attractor.sapargo.models.enums.CancellationDecision;
import kg.attractor.sapargo.models.enums.CancellationReviewStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "cancellation_reviews")
public class CancellationReview {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RoleName role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private CancellationReviewStatus status = CancellationReviewStatus.OPEN;

    @Column(name = "period_from", nullable = false)
    private OffsetDateTime periodFrom;

    @Column(name = "period_to", nullable = false)
    private OffsetDateTime periodTo;

    @Column(name = "agreed_orders", nullable = false)
    private int agreedOrders;

    @Column(name = "cancelled_orders", nullable = false)
    private int cancelledOrders;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CancellationDecision decision;

    @Column(name = "decision_reason", length = 1000)
    private String decisionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by_id")
    private User decidedBy;

    @Column(name = "decided_at")
    private OffsetDateTime decidedAt;

    @Column(name = "restriction_id")
    private UUID restrictionId;
}