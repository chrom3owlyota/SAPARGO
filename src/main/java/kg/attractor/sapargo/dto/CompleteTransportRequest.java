package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;

public record CompleteTransportRequest(@DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal totalPrice) {
}
