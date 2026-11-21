package kg.attractor.sapargo.models;

import jakarta.persistence.*;
import kg.attractor.sapargo.models.enums.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "balance_operations")
public class BalanceOperation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "driver_id", nullable = false)
    private UUID driverId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BalanceOperationType type;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "balance_after", nullable = false, precision = 19, scale = 2)
    private BigDecimal balanceAfter;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_type", length = 20)
    private OrderType orderType;

    @Column(name = "order_id")
    private UUID orderId;

    @Column(name = "order_link", length = 255)
    private String orderLink;

    @Column(name = "order_amount", precision = 19, scale = 2)
    private BigDecimal orderAmount;

    @Column(name = "commission_percent", precision = 5, scale = 2)
    private BigDecimal commissionPercent;

    @Column(name = "commission_enabled")
    private Boolean commissionEnabled;

    @Enumerated(EnumType.STRING)
    @Column(name = "commission_scope", length = 20)
    private CommissionScope commissionScope;

    @Column(name = "promotion_id", updatable = false)
    private UUID promotionId;
    @Enumerated(EnumType.STRING)
    @Column(name = "service_kind", length = 12, updatable = false)
    private PromotionKind serviceKind;
    @Enumerated(EnumType.STRING)
    @Column(name = "listing_type", length = 20, updatable = false)
    private ListingType listingType;
    @Column(name = "listing_id", updatable = false)
    private UUID listingId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id", updatable = false)
    private User createdBy;

    @Column(name = "request_id", updatable = false)
    private UUID requestId;

    @Column(name = "corrects_operation_id", updatable = false)
    private UUID correctsOperationId;
}
