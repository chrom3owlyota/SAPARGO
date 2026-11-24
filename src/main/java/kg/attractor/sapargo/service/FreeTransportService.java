package kg.attractor.sapargo.service;

import java.math.BigDecimal;
import kg.attractor.sapargo.dto.FreeTransportCreateRequest;
import kg.attractor.sapargo.dto.FreeTransportResponse;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.models.enums.FreeTransportMode;
import kg.attractor.sapargo.models.enums.VehicleType;

import java.time.LocalDate;
import java.util.UUID;

public interface FreeTransportService {
    FreeTransportResponse create(FreeTransportCreateRequest request);
    FreeTransportResponse update(UUID id, FreeTransportCreateRequest request);

    FreeTransportResponse findById(UUID id);

    PageResponse<FreeTransportResponse> search(FreeTransportMode mode, String fromLocalityKey,
            String toLocalityKey, String areaLocalityKey, LocalDate date, VehicleType vehicleType,
            int page, int size);

    PageResponse<FreeTransportResponse> findMine(MyScope scope, int page, int size);

    PageResponse<FreeTransportResponse> findByDriver(UUID driverId, int page, int size);

    FreeTransportResponse withdraw(UUID id);
    PageResponse<FreeTransportResponse> search(FreeTransportMode mode, String fromLocalityKey, String toLocalityKey, String areaLocalityKey,
            LocalDate date, VehicleType vehicleType, Integer minSeats, BigDecimal maxPrice, int page, int size);
}
