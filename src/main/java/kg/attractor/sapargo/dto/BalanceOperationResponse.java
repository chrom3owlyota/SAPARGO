package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record BalanceOperationResponse(UUID id, BalanceOperationType type, BigDecimal amount,
        BigDecimal balanceAfter, String reason, OrderType orderType, UUID orderId, String orderLink,
        BigDecimal orderAmount, BigDecimal commissionPercent, Boolean commissionEnabled,
        CommissionScope commissionScope, OffsetDateTime createdAt, UUID requestId, UUID promotionId, PromotionKind serviceKind, ListingType listingType, UUID listingId) {
}
