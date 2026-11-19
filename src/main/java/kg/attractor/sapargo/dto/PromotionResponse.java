package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.ListingType;
import kg.attractor.sapargo.models.enums.PromotionKind;
import kg.attractor.sapargo.models.enums.PromotionPaymentMethod;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record PromotionResponse(UUID id, ListingType listingType, UUID listingId, String ownerName,
        PromotionKind kind, BigDecimal price, String status, OffsetDateTime createdAt,
        OffsetDateTime demoPaidAt, OffsetDateTime startsAt, OffsetDateTime endsAt,
        String activatedBy, OffsetDateTime disabledAt, String disabledBy,
        UUID ownerId, String activationSource, OffsetDateTime terminatedAt, String terminationReason,
        UUID paymentId, PromotionPaymentMethod paymentMethod, UUID balanceOperationId) { }
