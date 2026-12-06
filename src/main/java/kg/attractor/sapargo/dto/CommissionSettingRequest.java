package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import kg.attractor.sapargo.models.enums.CommissionScope;
import kg.attractor.sapargo.models.enums.OrderType;

import java.math.BigDecimal;

@Schema(requiredProperties = {"scope"}, description = "Пересчёт настроек по выбранному уровню",
        example = """
                {"scope": "GENERAL","enabled": true,"percent": 8}
                """)
public record CommissionSettingRequest(CommissionScope scope, OrderType serviceType, String vehicleType,
                                       boolean enabled, BigDecimal percent, String serviceCategory) {
    public CommissionSettingRequest(CommissionScope scope, OrderType serviceType, String vehicleType,
                                    boolean enabled, BigDecimal percent) {
        this(scope, serviceType, vehicleType, enabled, percent, null);
    }
}
