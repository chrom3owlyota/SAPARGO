package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.*;
import kg.attractor.sapargo.models.enums.ComplaintReason;
import kg.attractor.sapargo.models.enums.OrderType;
import java.util.UUID;

public record ComplaintRequest(@NotNull OrderType orderType, @NotNull UUID orderId,
                               @NotNull ComplaintReason reason, @NotBlank @Size(max = 1000) String description) {
}
