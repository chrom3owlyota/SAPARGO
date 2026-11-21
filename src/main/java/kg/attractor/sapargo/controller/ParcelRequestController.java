package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ParcelCreateRequest;
import kg.attractor.sapargo.dto.ParcelRequestResponse;
import kg.attractor.sapargo.dto.PriceRequest;
import kg.attractor.sapargo.dto.TransportContactsResponse;
import kg.attractor.sapargo.service.ParcelRequestService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Посылки в поездках")
@RestController
@RequestMapping("/api")
public class ParcelRequestController {
    private final ParcelRequestService parcelRequestService;

    public ParcelRequestController(ParcelRequestService parcelRequestService) {
        this.parcelRequestService = parcelRequestService;
    }

    @Operation(summary = "Запросить отправку посылки в поездке",
            description = "Отправитель с телефоном, не водитель. ParcelCreateRequest. 201 ParcelRequestResponse, WAITING_PRICE.")
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (self_request)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (parcels_not_allowed, publication_closed, phone_required)")
    @PostMapping("/trips/{tripId}/parcel-requests")
    @ApiResponse(responseCode = "201", description = "Запрос на отправку посылки создан", useReturnTypeSchema = true)
    public ResponseEntity<ParcelRequestResponse> create(@PathVariable UUID tripId,
                                                        @Valid @RequestBody ParcelCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(parcelRequestService.create(tripId, request));
    }

    @Operation(summary = "Получить заявки на посылки в поездке",
            description = "Водитель поездки. page/size. 200 страница ParcelRequestResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (forbidden)")
    @GetMapping("/trips/{tripId}/parcel-requests")
    public PageResponse<ParcelRequestResponse> findByTrip(@PathVariable UUID tripId,
                                                          @RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(defaultValue = "20") int size) {
        return parcelRequestService.findByTrip(tripId, page, size);
    }

    @Operation(summary = "Посмотреть свои заявки на посылки",
            description = "Отправитель. scope/page/size. 200 страница своих ParcelRequestResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/my/parcel-requests")
    public PageResponse<ParcelRequestResponse> findMine(@RequestParam(required = false) String scope,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return parcelRequestService.findMine(MyScope.parse(scope), page, size);
    }

    @Operation(summary = "Открыть заявку на посылку",
            description = "Участники. 200 ParcelRequestResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/parcel-requests/{id}")
    public ParcelRequestResponse findById(@PathVariable UUID id) {
        return parcelRequestService.findById(id);
    }

    @Operation(summary = "Предложить цену доставки",
            description = "Водитель. PriceRequest. 200 ParcelRequestResponse, PRICE_OFFERED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state, publication_closed)")
    @PostMapping("/parcel-requests/{id}/quote")
    public ParcelRequestResponse quote(@PathVariable UUID id, @Valid @RequestBody PriceRequest request) {
        return parcelRequestService.quote(id, request);
    }

    @Operation(summary = "Принять цену доставки",
            description = "Отправитель. 200 ParcelRequestResponse, CONFIRMED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state, publication_closed)")
    @PostMapping("/parcel-requests/{id}/accept")
    public ParcelRequestResponse accept(@PathVariable UUID id) {
        return parcelRequestService.accept(id);
    }

    @Operation(summary = "Отклонить заявку на посылку",
            description = "Водитель до цены или отправитель после цены. 200 ParcelRequestResponse, REJECTED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state)")
    @PostMapping("/parcel-requests/{id}/reject")
    public ParcelRequestResponse reject(@PathVariable UUID id) {
        return parcelRequestService.reject(id);
    }

    @Operation(summary = "Отменить заявку на посылку",
            description = "Участники. 200 ParcelRequestResponse, CANCELLED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state)")
    @PostMapping("/parcel-requests/{id}/cancel")
    public ParcelRequestResponse cancel(@PathVariable UUID id) {
        return parcelRequestService.cancel(id);
    }

    @Operation(summary = "Посмотреть контакты по посылке",
            description = "Участники после подтверждения. 200 TransportContactsResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (contacts_unavailable)")
    @GetMapping("/parcel-requests/{id}/contacts")
    public TransportContactsResponse getContacts(@PathVariable UUID id) {
        return parcelRequestService.getContacts(id);
    }
}