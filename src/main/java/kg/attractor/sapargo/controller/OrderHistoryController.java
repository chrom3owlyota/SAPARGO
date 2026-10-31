package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.OrderHistoryResponse;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.service.OrderHistoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class OrderHistoryController {
    private final OrderHistoryService orders;

    public OrderHistoryController(OrderHistoryService orders) {
        this.orders = orders;
    }

    @GetMapping("/api/orders/{type}/{id}/history")
    public OrderHistoryResponse history(@PathVariable OrderType type, @PathVariable UUID id) {
        return orders.history(type, id);
    }
}
