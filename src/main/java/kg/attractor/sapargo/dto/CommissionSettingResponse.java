package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.CommissionScope;
import kg.attractor.sapargo.models.enums.OrderType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record CommissionSettingResponse(UUID id, CommissionScope scope, OrderType serviceType,
                                        String vehicleType, boolean enabled, BigDecimal percent,
                                        UUID updatedBy, OffsetDateTime updatedAt, String serviceCategory) {
}
