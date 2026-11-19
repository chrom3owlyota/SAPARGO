package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import kg.attractor.sapargo.models.enums.CommissionScope;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.VehicleType;

import java.math.BigDecimal;

@Schema(requiredProperties = {"scope"}, description = "Пересчёт настроек по выбранному уровню",
        example = """
                {"scope": "GENERAL","enabled": true,"percent": 8}
                """)
public record CommissionSettingRequest(CommissionScope scope, OrderType serviceType, VehicleType vehicleType,
                                       boolean enabled, BigDecimal percent) {
}
