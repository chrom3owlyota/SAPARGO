package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.CargoSort;
import kg.attractor.sapargo.service.CargoRequestService;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;
@Tag(name = "Грузовые перевозки")
@RestController
public class CargoRequestController {
    private final PublicationService publications;
    private final CargoRequestService cargo;
    public CargoRequestController(PublicationService publications, CargoRequestService cargo) {
        this.publications = publications;
        this.cargo = cargo;
    }
    @Operation(summary = "Опубликовать заявку на грузоперевозку",
            description = "Клиент с телефоном. CargoRequestCreateRequest. 201 CargoRequestResponse.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (phone_required)")
    @PostMapping("/api/cargo-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public CargoRequestResponse create(@Valid @RequestBody CargoRequestCreateRequest request) { return publications.createCargo(request); }
    @Operation(summary = "Изменить заявку на грузоперевозку",
            description = "Только автор. Тело как при публикации, поля проверяются заново. Доступно, пока водитель не выбран.")
    @ApiResponse(responseCode = "200", description = "Обновлённая заявка", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "publication_locked — исполнитель уже выбран или есть подтверждённые участники; publication_closed — объявление завершено, отменено или истекло")
    @PutMapping("/api/cargo-requests/{id}")
    public CargoRequestResponse update(@PathVariable UUID id, @Valid @RequestBody CargoRequestCreateRequest request) {
        return publications.updateCargo(id, request);
    }
    @Operation(summary = "Найти грузовые заявки",
            description = "Все. фильтры поиска, serviceCategory, maxPrice и sort: DEPARTURE (по умолчанию), PUBLISHED, PRICE_ASC, PRICE_DESC. 200 страница CargoRequestResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/api/cargo-requests")
    public PageResponse<CargoRequestResponse> search(
            @RequestParam(required = false) String fromLocalityKey,
            @RequestParam(required = false) String toLocalityKey,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String vehicleType, @RequestParam(required = false) CargoSort sort,
            @RequestParam(required = false) String maxPrice,
            @RequestParam(required = false) String serviceCategory,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        vehicleType = SearchFilterValues.code(vehicleType);
        serviceCategory = SearchFilterValues.code(serviceCategory);
        if (serviceCategory != null) return publications.searchCargo(fromLocalityKey, toLocalityKey, date, vehicleType,
                sort, maxPrice == null ? null : SearchFilterValues.maxPrice(maxPrice), serviceCategory, page, size);
        if (maxPrice == null) return publications.searchCargo(fromLocalityKey, toLocalityKey, date, vehicleType, sort, page, size);
        return publications.searchCargo(fromLocalityKey, toLocalityKey, date, vehicleType, sort, SearchFilterValues.maxPrice(maxPrice), page, size);
    }
    @Operation(summary = "Открыть грузовую заявку",
            description = "Все. ID заявки. 200 CargoRequestResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/cargo-requests/{id}")
    public CargoRequestResponse findById(@PathVariable UUID id) { return publications.getCargo(id); }
    @Operation(summary = "Получить контакт Telegram по грузовой заявке",
            description = "Приватный контакт своей заявки для формы редактирования. Постороннему пользователю или заявке без Telegram возвращается 404.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/cargo-requests/{id}/telegram-contact")
    public TelegramContactRequest telegram(@PathVariable UUID id) {
        return new TelegramContactRequest(cargo.getTelegramContact(id, CargoRequestKind.CARGO));
    }
    @Operation(summary = "Посмотреть свои грузовые заявки",
            description = "Вошедший. scope/page/size. 200 страница своих CargoRequestResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/api/my/cargo-requests")
    public PageResponse<CargoRequestResponse> mine(@RequestParam(required = false) String scope,
                                                   @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return publications.myCargo(MyScope.parse(scope), page, size);
    }
    @Operation(summary = "Отменить перевозку груза",
            description = "Автор либо выбранный водитель. 200 CargoRequestResponse, status=CANCELLED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state)")
    @PostMapping("/api/cargo-requests/{id}/cancel")
    public CargoRequestResponse cancel(@PathVariable UUID id) { return publications.finishCargo(id, false); }
    @Operation(summary = "Завершить перевозку груза",
            description = "Только выбранный водитель. 200 CargoRequestResponse, status=COMPLETED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state)")
    @PostMapping("/api/cargo-requests/{id}/complete")
    public CargoRequestResponse complete(@PathVariable UUID id) { return publications.finishCargo(id, true); }

}