package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.AdminOrderResponse;
import kg.attractor.sapargo.dto.AdminOrderSummaryResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.models.enums.OrderType;

import java.util.UUID;

public interface AdminOrderService {
    PageResponse<AdminOrderSummaryResponse> search(OrderType type, String status, UUID participantId, String q, int page, int size);

    AdminOrderResponse findById(OrderType type, UUID id);

    AdminOrderResponse cancel(OrderType type, UUID id, ReasonRequest request);
}
