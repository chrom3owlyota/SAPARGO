package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.ParcelOfferService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Посылки")
@RestController
@RequestMapping("/api")
public class ParcelOfferController {
    private final ParcelOfferService offers;

    public ParcelOfferController(ParcelOfferService offers) {
        this.offers = offers;
    }

    @Operation(summary = "Предложить доставку посылки",
            description = "Водитель с телефоном и авто, JSON `{price, pickupAt, comment?}`. 201 ParcelOfferResponse, `PENDING`.")
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (self_request)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (duplicate_offer, offer_rejected, publication_closed)")
    @PostMapping("/parcel-orders/{parcelOrderId}/offers")
    @ApiResponse(responseCode = "201", description = "Предложение по посылке создано", useReturnTypeSchema = true)
    public ResponseEntity<ParcelOfferResponse> create(@PathVariable UUID parcelOrderId,
                                                       @Valid @RequestBody ParcelOfferCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(offers.create(parcelOrderId, request));
    }

    @Operation(summary = "Получить предложения по объявлению о посылке",
            description = "Автор публикации, `page` и `size`. 200 страница ParcelOfferResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён")
    @GetMapping("/parcel-orders/{parcelOrderId}/offers")
    public PageResponse<ParcelOfferResponse> findByParcelOrder(@PathVariable UUID parcelOrderId,
                                                                 @RequestParam(defaultValue = "0") int page,
                                                                 @RequestParam(defaultValue = "20") int size) {
        return offers.findByParcelOrder(parcelOrderId, page, size);
    }

    @Operation(summary = "Посмотреть свои предложения доставки",
            description = "Свои предложения, `scope=active/history` или без фильтра, `page` и `size`. 200 страница ParcelOfferResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/my/parcel-offers")
    public PageResponse<ParcelOfferResponse> findMine(@RequestParam(required = false) String scope,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return offers.findMine(MyScope.parse(scope), page, size);
    }

    @Operation(summary = "Открыть предложение доставки",
            description = "Водитель предложения или отправитель. 200 ParcelOfferResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна")
    @GetMapping("/parcel-offers/{id}")
    public ParcelOfferResponse findById(@PathVariable UUID id) {
        return offers.findById(id);
    }

    @Operation(summary = "Выбрать предложение доставки",
            description = "Автор публикации выбирает водителя. 200 ParcelOfferResponse, `ACCEPTED`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием")
    @PostMapping("/parcel-offers/{id}/accept")
    public ParcelOfferResponse accept(@PathVariable UUID id) {
        return offers.accept(id);
    }

    @Operation(summary = "Отозвать предложение доставки",
            description = "Водитель отзывает своё ожидающее предложение. 200 ParcelOfferResponse, `WITHDRAWN`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием")
    @PostMapping("/parcel-offers/{id}/withdraw")
    public ParcelOfferResponse withdraw(@PathVariable UUID id) {
        return offers.withdraw(id);
    }

    @Operation(summary = "Отклонить предложение доставки",
            description = "Отправитель отклоняет одно ожидающее предложение, заявка остаётся открытой. 200 ParcelOfferResponse, `REJECTED`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state, publication_closed)")
    @PostMapping("/parcel-offers/{id}/reject")
    public ParcelOfferResponse reject(@PathVariable UUID id) {
        return offers.reject(id);
    }

    @Operation(summary = "Посмотреть контакты сторон доставки",
            description = "Два участника после выбора и после завершения. 200 TransportContactsResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (contacts_unavailable)")
    @GetMapping("/parcel-offers/{id}/contacts")
    public TransportContactsResponse contacts(@PathVariable UUID id) {
        return offers.getContacts(id);
    }

    @Operation(summary = "Завершить доставку посылки",
            description = "Выбранный водитель завершает перевозку. 200 ParcelOfferResponse выбранного предложения.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна")
    @PostMapping("/parcel-orders/{parcelOrderId}/complete")
    public ParcelOfferResponse complete(@PathVariable UUID parcelOrderId) {
        return offers.complete(parcelOrderId);
    }
}
