package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AdminOrderResponse;
import kg.attractor.sapargo.dto.AdminOrderSummaryResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.service.AdminOrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class AdminOrderController {
    private final AdminOrderService orders;

    public AdminOrderController(AdminOrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/api/admin/orders")
    public PageResponse<AdminOrderSummaryResponse> search(
            @RequestParam(required = false) OrderType type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID participantId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return orders.search(type, status, participantId, q, page, size);
    }

    @GetMapping("/api/admin/orders/{type}/{id}")
    public AdminOrderResponse findById(@PathVariable OrderType type, @PathVariable UUID id) {
        return orders.findById(type, id);
    }

    @PostMapping("/api/admin/orders/{type}/{id}/cancel")
    public AdminOrderResponse cancel(@PathVariable OrderType type, @PathVariable UUID id,
                                     @Valid @RequestBody ReasonRequest request) {
        return orders.cancel(type, id, request);
    }
}
