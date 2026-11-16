package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import kg.attractor.sapargo.models.enums.CancellationKind;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.RoleName;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "order_cancellations")
public class OrderCancellation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_type", nullable = false, length = 20)
    private OrderType orderType;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "initiator_id")
    private User initiator;

    @Enumerated(EnumType.STRING)
    @Column(name = "initiator_role", length = 10)
    private RoleName initiatorRole;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private CancellationKind kind;

    @Column(length = 1000)
    private String reason;

    @Column(name = "cancelled_at", nullable = false)
    private OffsetDateTime cancelledAt;

    @Column(nullable = false)
    private boolean excused;

    @Column(name = "excused_reason", length = 1000)
    private String excusedReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "excused_by_id")
    private User excusedBy;

    @Column(name = "excused_at")
    private OffsetDateTime excusedAt;
}