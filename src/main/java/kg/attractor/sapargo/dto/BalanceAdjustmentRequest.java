package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record BalanceAdjustmentRequest(
        @NotNull @DecimalMin("-1000000000.00") @DecimalMax("1000000000.00") @Digits(integer = 10, fraction = 2)
        BigDecimal amount,
        @NotBlank @Size(max = 1000) String reason,
        @NotNull UUID requestId,
        UUID correctsOperationId
) {
}
