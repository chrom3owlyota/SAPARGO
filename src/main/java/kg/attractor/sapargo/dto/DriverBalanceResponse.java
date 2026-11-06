package kg.attractor.sapargo.dto;

import java.math.BigDecimal;

public record DriverBalanceResponse(BigDecimal amount, String currency, boolean restricted) {
}
