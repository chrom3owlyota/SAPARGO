package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.FreeTransportRequestService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Свободный транспорт")
@RestController
public class FreeTransportRequestController {
    private final FreeTransportRequestService requests;

    public FreeTransportRequestController(FreeTransportRequestService requests) {
        this.requests = requests;
    }

    @Operation(summary = "Подать заявку на свободный транспорт",
            description = "Отправить запрос.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @PostMapping("/api/free-transports/{id}/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public FreeTransportRequestResponse create(@PathVariable UUID id,
            @Valid @RequestBody FreeTransportRequestCreateRequest request) {
        return requests.create(id, request);
    }

    @Operation(summary = "Получить заявки на объявление",
            description = "Запросы к объявлению, только водитель.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/free-transports/{id}/requests")
    public PageResponse<FreeTransportRequestResponse> forTransport(@PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return requests.findByTransport(id, page, size);
    }

    @Operation(summary = "Посмотреть свои заявки на транспорт",
            description = "Свои входящие и исходящие запросы. `scope=active/history`, необязательный `freeTransportId`, `page`, `size`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/my/free-transport-requests")
    public PageResponse<FreeTransportRequestResponse> mine(@RequestParam(required = false) String scope,
            @RequestParam(required = false) UUID freeTransportId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return requests.findMine(MyScope.parse(scope), freeTransportId, page, size);
    }

    @Operation(summary = "Принять заявку на транспорт",
            description = "Принять, только водитель. Для цены за рейс согласованной считается цена объявления. "
                    + "Для договорной и почасовой цены обязательно `agreedPrice` — сумма, согласованная с клиентом; "
                    + "без неё 400 `agreedPrice: required`. Сумма фиксируется в заказе и показывается обоим участникам.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PostMapping("/api/free-transport-requests/{id}/accept")
    public FreeTransportRequestResponse accept(@PathVariable UUID id,
            @Valid @RequestBody(required = false) AcceptTransportRequest body) {
        return requests.accept(id, body == null ? null : body.agreedPrice());
    }

    @Operation(summary = "Отклонить заявку на транспорт",
            description = "Отклонить ожидающий запрос, только водитель.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PostMapping("/api/free-transport-requests/{id}/reject")
    public FreeTransportRequestResponse reject(@PathVariable UUID id) {
        return requests.reject(id);
    }

    @Operation(summary = "Отменить заявку на транспорт",
            description = "Отменить ожидающий или принятый запрос, любая сторона.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PostMapping("/api/free-transport-requests/{id}/cancel")
    public FreeTransportRequestResponse cancel(@PathVariable UUID id) {
        return requests.cancel(id);
    }

    @Operation(summary = "Завершить заказ транспорта",
            description = "Завершить принятый заказ, только водитель.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PostMapping("/api/free-transport-requests/{id}/complete")
    public FreeTransportRequestResponse complete(@PathVariable UUID id,
            @Valid @RequestBody(required = false) CompleteTransportRequest body) {
        return body == null ? requests.complete(id) : requests.complete(id, body.totalPrice());
    }

    @Operation(summary = "Посмотреть контакты по заказу транспорта",
            description = "Контакты участников принятого или завершённого заказа.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/free-transport-requests/{id}/contacts")
    public TransportContactsResponse contacts(@PathVariable UUID id) {
        return requests.getContacts(id);
    }
}
