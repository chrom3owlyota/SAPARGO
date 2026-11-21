package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

@Schema(description = "Демонстрационное пополнение собственного баланса водителя. Реквизиты карты не передаются.",
        example = """
                {"amount":"500.00","requestId":"0b8f8f2e-5d0c-4b8b-9f3a-2a1d6c7e9f10"}
                """)
public record DriverBalanceTopUpRequest(
        @NotNull @DecimalMin("0.01") @DecimalMax("1000000000.00") @Digits(integer = 10, fraction = 2) BigDecimal amount,
        @NotNull UUID requestId
) { }
