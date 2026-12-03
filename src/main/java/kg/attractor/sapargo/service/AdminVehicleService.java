package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.AdminVehicleResponse;
import kg.attractor.sapargo.dto.PageResponse;

import java.util.UUID;

public interface AdminVehicleService {
    PageResponse<AdminVehicleResponse> search(String query, String type, String status, int page, int size);

    AdminVehicleResponse findById(UUID id);

    AdminVehicleResponse restrict(UUID id, String reason);

    AdminVehicleResponse lift(UUID id, String reason);
}
