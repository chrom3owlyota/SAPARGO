package kg.attractor.sapargo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kg.attractor.sapargo.models.enums.PromotionPaymentMethod;
import kg.attractor.sapargo.models.enums.PromotionPaymentOutcome;
import java.util.List;
import java.util.UUID;

/** Each service keeps its own immutable request identifier and payment record. */
public record PromotionBatchPaymentRequest(
        @NotNull @Size(min = 1, max = 3) List<@NotNull @Valid Item> items,
        @NotNull PromotionPaymentMethod method,
        @NotNull PromotionPaymentOutcome outcome) {
    public record Item(@NotNull UUID promotionId, @NotNull UUID requestId) { }
}
