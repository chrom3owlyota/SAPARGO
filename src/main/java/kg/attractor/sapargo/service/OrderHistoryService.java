package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.OrderHistoryResponse;
import kg.attractor.sapargo.models.enums.OrderType;

import java.util.UUID;

public interface OrderHistoryService {
    OrderHistoryResponse history(OrderType type, UUID id);
}
