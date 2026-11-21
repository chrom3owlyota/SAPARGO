package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.dto.OrderHistoryResponse;
import kg.attractor.sapargo.models.enums.OrderType;
import kg.attractor.sapargo.service.OrderHistoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Заказы")
@RestController
public class OrderHistoryController {
    private final OrderHistoryService orders;

    public OrderHistoryController(OrderHistoryService orders) {
        this.orders = orders;
    }

    @Operation(summary = "Посмотреть историю заказа",
            description = "Только участники заказа. 200 OrderHistoryResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/orders/{type}/{id}/history")
    public OrderHistoryResponse history(@PathVariable OrderType type, @PathVariable UUID id) {
        return orders.history(type, id);
    }
}
