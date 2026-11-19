package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.PromotionPaymentMethod;
import kg.attractor.sapargo.models.enums.PromotionPaymentOutcome;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record PromotionPaymentResponse(UUID id, UUID promotionId, UUID ownerId, UUID requestId,
        PromotionPaymentMethod method, PromotionPaymentOutcome outcome, BigDecimal amount,
        OffsetDateTime createdAt, OffsetDateTime paidAt, OffsetDateTime startsAt, OffsetDateTime endsAt,
        UUID balanceOperationId, BigDecimal balanceAfter, PromotionPaymentOutcome requestedOutcome, String failureCode, boolean legacy) { }
