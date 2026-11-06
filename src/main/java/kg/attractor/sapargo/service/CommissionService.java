package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.CommissionCalculationResponse;
import kg.attractor.sapargo.dto.CommissionSettingRequest;
import kg.attractor.sapargo.dto.CommissionSettingResponse;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.models.enums.VehicleType;

import java.math.BigDecimal;
import java.util.List;

public interface CommissionService {
    List<CommissionSettingResponse> listSettings();
    CommissionSettingResponse upsert(CommissionSettingRequest request);
    void delete(java.util.UUID id);
    CommissionCalculationResponse calculate(OrderType serviceType, VehicleType vehicleType, BigDecimal amount);
}
