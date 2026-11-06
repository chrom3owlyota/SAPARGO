package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.OrderHistoryResponse;
import kg.attractor.sapargo.models.enums.OrderType;

import kg.attractor.sapargo.dto.AdminOrderSummaryResponse;
import kg.attractor.sapargo.dto.PageResponse;

import java.util.UUID;

public interface OrderHistoryService {
    PageResponse<AdminOrderSummaryResponse> complaintOrders(UUID participant, int page, int size);

    AdminOrderSummaryResponse complaintOrder(UUID participant, OrderType type, UUID id);

    OrderHistoryResponse history(OrderType type, UUID id);
}
