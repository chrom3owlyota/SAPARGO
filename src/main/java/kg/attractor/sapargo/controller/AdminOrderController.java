package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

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

@Tag(name = "Администрирование · Заказы")
@RestController
public class AdminOrderController {
    private final AdminOrderService orders;

    public AdminOrderController(AdminOrderService orders) {
        this.orders = orders;
    }

    @Operation(summary = "Найти заказы",
            description = "Только ADMIN. type, status, participantId, page, size. 200 страница AdminOrderSummaryResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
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

    @Operation(summary = "Открыть карточку заказа",
            description = "Только ADMIN. 200 AdminOrderResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/admin/orders/{type}/{id}")
    public AdminOrderResponse findById(@PathVariable OrderType type, @PathVariable UUID id) {
        return orders.findById(type, id);
    }

    @Operation(summary = "Отменить заказ от имени администрации",
            description = "Только ADMIN. `{\"reason\":\"...\"}`. 200 AdminOrderResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state, participant_not_blocked)")
    @PostMapping("/api/admin/orders/{type}/{id}/cancel")
    public AdminOrderResponse cancel(@PathVariable OrderType type, @PathVariable UUID id,
                                     @Valid @RequestBody ReasonRequest request) {
        return orders.cancel(type, id, request);
    }
}
