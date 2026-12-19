package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.PassengerRequestService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@Tag(name = "Бронирование мест")
@RestController
@RequestMapping("/api")
public class PassengerRequestController {
    private final PassengerRequestService service;
    public PassengerRequestController(PassengerRequestService service) { this.service = service; }
    @Operation(summary = "Запросить место в поездке",
            description = "Клиент с телефоном, не водитель этой поездки. 201 PassengerRequestResponse, PENDING.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (self_request)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (duplicate_request, no_seats, publication_closed, phone_required)")
    @PostMapping("/trips/{tripId}/passenger-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public PassengerRequestResponse create(@PathVariable UUID tripId) { return service.create(tripId); }
    @Operation(summary = "Посмотреть заявки пассажиров поездки",
            description = "Водитель поездки. page/size. 200 страница PassengerRequestResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (forbidden)")
    @GetMapping("/trips/{tripId}/passenger-requests")
    public PageResponse<PassengerRequestResponse> byTrip(@PathVariable UUID tripId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.findByTrip(tripId, page, size);
    }
    @Operation(summary = "Посмотреть свои заявки на места",
            description = "Клиент. scope/page/size. 200 страница своих PassengerRequestResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/my/passenger-requests")
    public PageResponse<PassengerRequestResponse> mine(@RequestParam(required = false) String scope,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.findMine(MyScope.parse(scope), page, size);
    }
    @Operation(summary = "Открыть заявку пассажира",
            description = "Участники. 200 PassengerRequestResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/passenger-requests/{id}")
    public PassengerRequestResponse get(@PathVariable UUID id) { return service.findById(id); }
    @Operation(summary = "Подтвердить место пассажира",
            description = "Для договорной поездки передайте agreedPrice от 1 до 20 000 сом за место.")
    @ApiResponse(responseCode = "400", description = "Неверная согласованная цена")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (no_seats, publication_closed, invalid_state)")
    @PostMapping("/passenger-requests/{id}/confirm")
    public PassengerRequestResponse confirm(@PathVariable UUID id,
            @jakarta.validation.Valid @RequestBody(required = false) ConfirmSeatRequest body) {
        return service.confirm(id, body == null ? null : body.agreedPrice());
    }

    @Operation(summary = "Отклонить заявку пассажира",
            description = "Водитель. 200 PassengerRequestResponse, REJECTED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state)")
    @PostMapping("/passenger-requests/{id}/reject")
    public PassengerRequestResponse reject(@PathVariable UUID id) { return service.reject(id); }
    @Operation(summary = "Отменить бронирование",
            description = "Пассажир или водитель. 200 PassengerRequestResponse, CANCELLED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state)")
    @PostMapping("/passenger-requests/{id}/cancel")
    public PassengerRequestResponse cancel(@PathVariable UUID id) { return service.cancel(id); }
    @Operation(summary = "Посмотреть контакты по бронированию",
            description = "Участники после подтверждения. 200 TransportContactsResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (contacts_unavailable)")
    @GetMapping("/passenger-requests/{id}/contacts")
    public TransportContactsResponse contacts(@PathVariable UUID id) { return service.getContacts(id); }
}
