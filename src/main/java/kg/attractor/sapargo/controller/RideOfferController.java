
package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.RideOfferCreateRequest;
import kg.attractor.sapargo.dto.RideOfferResponse;
import kg.attractor.sapargo.dto.TransportContactsResponse;
import kg.attractor.sapargo.service.RideOfferService;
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

@Tag(name = "Поиск водителя")
@RestController
@RequestMapping("/api")
public class RideOfferController {

    private final RideOfferService rideOfferService;

    public RideOfferController(RideOfferService rideOfferService) {
        this.rideOfferService = rideOfferService;
    }

    @Operation(summary = "Предложить поездку пассажиру",
            description = "Водитель с телефоном и авто, JSON `{price, comment?}`. 201 RideOfferResponse, `PENDING`.")
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (self_request)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (duplicate_offer, offer_rejected, publication_closed)")
    @PostMapping("/ride-requests/{rideRequestId}/offers")
    @ApiResponse(responseCode = "201", description = "Предложение по заявке пассажира создано", useReturnTypeSchema = true)
    public ResponseEntity<RideOfferResponse> create(
            @PathVariable UUID rideRequestId,
            @Valid @RequestBody RideOfferCreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(rideOfferService.create(rideRequestId, request));
    }

    @Operation(summary = "Получить предложения по заявке пассажира",
            description = "Автор публикации, `page` и `size`. 200 страница RideOfferResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён")
    @GetMapping("/ride-requests/{rideRequestId}/offers")
    public PageResponse<RideOfferResponse> findByRideRequest(
            @PathVariable UUID rideRequestId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return rideOfferService.findByRideRequest(rideRequestId, page, size);
    }

    @Operation(summary = "Посмотреть свои предложения поездки",
            description = "Свои предложения, `scope=active/history` или без фильтра, `page` и `size`. 200 страница RideOfferResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/my/ride-offers")
    public PageResponse<RideOfferResponse> findMine(
            @RequestParam(required = false) String scope,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return rideOfferService.findMine(MyScope.parse(scope), page, size);
    }

    @Operation(summary = "Открыть предложение поездки",
            description = "Водитель предложения или пассажир. 200 RideOfferResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна")
    @GetMapping("/ride-offers/{id}")
    public RideOfferResponse findById(@PathVariable UUID id) {
        return rideOfferService.findById(id);
    }

    @Operation(summary = "Выбрать предложение поездки",
            description = "Автор публикации выбирает водителя. 200 RideOfferResponse, `ACCEPTED`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием")
    @PostMapping("/ride-offers/{id}/accept")
    public RideOfferResponse accept(@PathVariable UUID id) {
        return rideOfferService.accept(id);
    }

    @Operation(summary = "Отозвать предложение поездки",
            description = "Водитель отзывает своё ожидающее предложение. 200 RideOfferResponse, `WITHDRAWN`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием")
    @PostMapping("/ride-offers/{id}/withdraw")
    public RideOfferResponse withdraw(@PathVariable UUID id) {
        return rideOfferService.withdraw(id);
    }

    @Operation(summary = "Отклонить предложение поездки",
            description = "Пассажир отклоняет одно ожидающее предложение, заявка остаётся открытой. 200 RideOfferResponse, `REJECTED`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state, publication_closed)")
    @PostMapping("/ride-offers/{id}/reject")
    public RideOfferResponse reject(@PathVariable UUID id) {
        return rideOfferService.reject(id);
    }

    @Operation(summary = "Посмотреть контакты по выбранному предложению",
            description = "Два участника после выбора и после завершения. 200 TransportContactsResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (contacts_unavailable)")
    @GetMapping("/ride-requests/{rideRequestId}/contacts")
    public TransportContactsResponse getContacts(
            @PathVariable UUID rideRequestId
    ) {
        return rideOfferService.getContacts(rideRequestId);
    }
}
