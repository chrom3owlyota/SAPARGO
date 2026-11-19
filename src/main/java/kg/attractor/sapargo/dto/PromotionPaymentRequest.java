package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotNull;
import kg.attractor.sapargo.models.enums.PromotionPaymentMethod;
import kg.attractor.sapargo.models.enums.PromotionPaymentOutcome;
import java.util.UUID;

// Card inputs exist only in the demo UI. They are never transmitted or persisted.
public record PromotionPaymentRequest(@NotNull UUID requestId, @NotNull PromotionPaymentMethod method,
                                      @NotNull PromotionPaymentOutcome outcome) { }
