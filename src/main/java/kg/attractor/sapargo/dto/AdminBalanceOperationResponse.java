package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.BalanceOperationType;
import kg.attractor.sapargo.models.enums.CommissionScope;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.PromotionKind;
import kg.attractor.sapargo.models.enums.ListingType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminBalanceOperationResponse(
        UUID id,
        UUID driverId,
        BalanceOperationType type,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal balanceBefore,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal balanceAfter,
        String reason,
        OrderType orderType,
        UUID orderId,
        String orderLink,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal orderAmount,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal commissionPercent,
        Boolean commissionEnabled,
        CommissionScope commissionScope,
        UserSummaryResponse createdBy,
        UUID correctsOperationId,
        OffsetDateTime createdAt, UUID requestId, UUID promotionId, PromotionKind serviceKind, ListingType listingType, UUID listingId
) {
}
