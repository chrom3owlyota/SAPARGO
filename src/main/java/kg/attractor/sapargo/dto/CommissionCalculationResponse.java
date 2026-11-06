package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.CommissionScope;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.VehicleType;

import java.math.BigDecimal;

public record CommissionCalculationResponse(OrderType serviceType, VehicleType vehicleType, BigDecimal amount,
                                            BigDecimal percent, BigDecimal commission, CommissionScope appliedScope,
                                            boolean enabled) {
}
