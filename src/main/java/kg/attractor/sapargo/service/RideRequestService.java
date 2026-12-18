package kg.attractor.sapargo.service;

import java.math.BigDecimal;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.RideRequestCreateRequest;
import kg.attractor.sapargo.dto.RideRequestResponse;
import kg.attractor.sapargo.models.enums.RideSort;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

public interface RideRequestService {
    RideRequestResponse create(RideRequestCreateRequest request);
    RideRequestResponse update(UUID id, RideRequestCreateRequest request);
    PageResponse<RideRequestResponse> search(String fromLocalityKey, String toLocalityKey, LocalDate date,
                                             int page, int size);
    RideRequestResponse findById(UUID id);
    PageResponse<RideRequestResponse> findMine(int page, int size);
    String getTelegramContact(UUID id);
    String updateTelegramContact(UUID id, String contact);
    RideRequestResponse cancel(UUID id);

    @Transactional
    RideRequestResponse complete(UUID id);
    PageResponse<RideRequestResponse> search(String fromLocalityKey, String toLocalityKey, LocalDate date,
                                             Integer minSeats, BigDecimal maxPrice, String vehicleType, int page, int size);
    PageResponse<RideRequestResponse> search(String fromLocalityKey, String toLocalityKey, LocalDate date,
                                             Integer minSeats, BigDecimal maxPrice, String vehicleType, RideSort sort, int page, int size);
}
