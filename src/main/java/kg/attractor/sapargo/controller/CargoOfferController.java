package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.CargoOfferCreateRequest;
import kg.attractor.sapargo.dto.CargoOfferResponse;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.TransportContactsResponse;
import kg.attractor.sapargo.service.CargoOfferService;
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

@Tag(name = "Грузовые перевозки")
@RestController
@RequestMapping("/api")
public class CargoOfferController {
    private final CargoOfferService cargoOfferService;

    public CargoOfferController(CargoOfferService cargoOfferService) {
        this.cargoOfferService = cargoOfferService;
    }

    @Operation(summary = "Предложить перевозку груза",
            description = "Водитель с телефоном/авто, не автор. CargoOfferCreateRequest. 201 CargoOfferResponse, PENDING.")
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (self_request)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (duplicate_offer, offer_rejected, publication_closed, vehicle_required, phone_required, vehicle_type_mismatch)")
    @PostMapping("/cargo-requests/{cargoRequestId}/offers")
    @ApiResponse(responseCode = "201", description = "Предложение по грузу создано", useReturnTypeSchema = true)
    public ResponseEntity<CargoOfferResponse> create(@PathVariable UUID cargoRequestId,
                                                     @Valid @RequestBody CargoOfferCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cargoOfferService.create(cargoRequestId, request));
    }

    @Operation(summary = "Получить предложения по грузовой заявке",
            description = "Автор заявки. page/size. 200 страница CargoOfferResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (forbidden)")
    @GetMapping("/cargo-requests/{cargoRequestId}/offers")
    public PageResponse<CargoOfferResponse> findByCargoRequest(@PathVariable UUID cargoRequestId,
                                                               @RequestParam(defaultValue = "0") int page,
                                                               @RequestParam(defaultValue = "20") int size) {
        return cargoOfferService.findByCargoRequest(cargoRequestId, page, size);
    }

    @Operation(summary = "Посмотреть свои предложения водителя",
            description = "Водитель. scope/page/size. 200 страница своих CargoOfferResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/my/cargo-offers")
    public PageResponse<CargoOfferResponse> findMine(@RequestParam(required = false) String scope,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return cargoOfferService.findMine(MyScope.parse(scope), page, size);
    }

    @Operation(summary = "Открыть предложение водителя",
            description = "Водитель предложения или автор заявки. 200 CargoOfferResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/cargo-offers/{id}")
    public CargoOfferResponse findById(@PathVariable UUID id) {
        return cargoOfferService.findById(id);
    }

    @Operation(summary = "Выбрать предложение водителя",
            description = "Автор заявки. 200 CargoOfferResponse, ACCEPTED. родитель DRIVER_SELECTED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (driver_already_selected, publication_closed, invalid_state)")
    @PostMapping("/cargo-offers/{id}/accept")
    public CargoOfferResponse accept(@PathVariable UUID id) {
        return cargoOfferService.accept(id);
    }

    @Operation(summary = "Отозвать предложение водителя",
            description = "Водитель предложения. 200 CargoOfferResponse, WITHDRAWN.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state)")
    @PostMapping("/cargo-offers/{id}/withdraw")
    public CargoOfferResponse withdraw(@PathVariable UUID id) {
        return cargoOfferService.withdraw(id);
    }

    @Operation(summary = "Отклонить предложение водителя",
            description = "Автор заявки отклоняет одно ожидающее предложение, заявка остаётся открытой. 200 CargoOfferResponse, REJECTED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state, publication_closed)")
    @PostMapping("/cargo-offers/{id}/reject")
    public CargoOfferResponse reject(@PathVariable UUID id) {
        return cargoOfferService.reject(id);
    }

    @Operation(summary = "Посмотреть контакты участников перевозки",
            description = "Участники принятого предложения. 200 TransportContactsResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (contacts_unavailable)")
    @GetMapping("/cargo-offers/{id}/contacts")
    public TransportContactsResponse getContacts(@PathVariable UUID id) {
        return cargoOfferService.getContacts(id);
    }
}