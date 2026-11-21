package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Корректировка баланса водителя",
        example = """
                {"amount": -50,"reason": "Исправление суммы по квитанции 15","requestId": "af43700c-2b98-44ad-8b37-e61d5870d6a5","correctsOperationId": "512fa66d-410d-4204-a144-9cd0fb78e7b2"}
                """)
public record BalanceAdjustmentRequest(
        @NotNull @DecimalMin("-1000000000.00") @DecimalMax("1000000000.00") @Digits(integer = 10, fraction = 2)
        BigDecimal amount,
        @NotBlank @Size(max = 1000) String reason,
        @NotNull UUID requestId,
        UUID correctsOperationId
) {
}
