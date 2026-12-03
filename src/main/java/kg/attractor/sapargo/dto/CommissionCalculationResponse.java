package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.CommissionScope;
import kg.attractor.sapargo.models.enums.OrderType;

import java.math.BigDecimal;

public record CommissionCalculationResponse(OrderType serviceType, String vehicleType, BigDecimal amount,
                                            BigDecimal percent, BigDecimal commission, CommissionScope appliedScope,
                                            boolean enabled, String serviceCategory) {
}
