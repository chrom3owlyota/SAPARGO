package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record AdminDriverBalanceResponse(
        AdminBalanceDriverResponse driver,
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount,
        String currency,
        boolean negative,
        boolean canTakeNewOrders,
        OffsetDateTime lastChangedAt,
        long operationsCount,
        List<AdminRestrictionResponse> activeRestrictions
) {
}
