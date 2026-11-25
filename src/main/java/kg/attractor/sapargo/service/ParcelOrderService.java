package kg.attractor.sapargo.service;

import kg.attractor.sapargo.models.enums.VehicleType;
import java.math.BigDecimal;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ParcelOrderCreateRequest;
import kg.attractor.sapargo.dto.ParcelOrderResponse;

import java.time.LocalDate;
import java.util.UUID;

public interface ParcelOrderService {
    ParcelOrderResponse create(ParcelOrderCreateRequest request);
    ParcelOrderResponse update(UUID id, ParcelOrderCreateRequest request);
    ParcelOrderResponse findById(UUID id);
    PageResponse<ParcelOrderResponse> search(String fromKey, String toKey, LocalDate date, int page, int size);
    PageResponse<ParcelOrderResponse> findMine(int page, int size);
    ParcelOrderResponse cancel(UUID id);
    PageResponse<ParcelOrderResponse> search(String fromKey, String toKey, LocalDate date,
            VehicleType vehicleType, BigDecimal maxPrice, int page, int size);
}
