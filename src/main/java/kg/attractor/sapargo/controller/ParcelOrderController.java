package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ParcelOrderCreateRequest;
import kg.attractor.sapargo.dto.ParcelOrderResponse;
import kg.attractor.sapargo.service.ParcelOrderService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@Tag(name = "Посылки")
@RestController
public class ParcelOrderController {
    private final ParcelOrderService orders;

    public ParcelOrderController(ParcelOrderService orders) {
        this.orders = orders;
    }

    @Operation(summary = "Опубликовать объявление о посылке",
            description = "Вошедший с телефоном. ParcelOrderCreateRequest. 201 ParcelOrderResponse.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (phone_required)")
    @PostMapping("/api/parcel-orders")
    @ResponseStatus(HttpStatus.CREATED)
    public ParcelOrderResponse create(@Valid @RequestBody ParcelOrderCreateRequest request) {
        return orders.create(request);
    }

    @Operation(summary = "Изменить объявление о посылке",
            description = "Только автор. Тело как при публикации, поля проверяются заново. Доступно, пока водитель не выбран.")
    @ApiResponse(responseCode = "200", description = "Обновлённое объявление", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "publication_locked - исполнитель уже выбран; publication_closed - объявление завершено, отменено или истекло")
    @PutMapping("/api/parcel-orders/{id}")
    public ParcelOrderResponse update(@PathVariable UUID id, @Valid @RequestBody ParcelOrderCreateRequest request) {
        return orders.update(id, request);
    }

    @Operation(summary = "Найти объявления о посылках",
            description = "Все. fromLocalityKey, toLocalityKey, date, vehicleType, maxPrice, page, size. 200 страница ParcelOrderResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/api/parcel-orders")
    public PageResponse<ParcelOrderResponse> search(
            @RequestParam(required = false) String fromLocalityKey,
            @RequestParam(required = false) String toLocalityKey,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String maxPrice,
            @RequestParam(required = false) String vehicleType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        vehicleType = SearchFilterValues.code(vehicleType);
        if (maxPrice == null && vehicleType == null) return orders.search(fromLocalityKey, toLocalityKey, date, page, size);
        return orders.search(fromLocalityKey, toLocalityKey, date, vehicleType, SearchFilterValues.maxPrice(maxPrice), page, size);
    }

    @Operation(summary = "Открыть объявление о посылке",
            description = "Все. 200 ParcelOrderResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/parcel-orders/{id}")
    public ParcelOrderResponse findById(@PathVariable UUID id) {
        return orders.findById(id);
    }

    @Operation(summary = "Получить свои объявления о посылках",
            description = "Вошедший. page, size. 200 страница своих ParcelOrderResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/api/my/parcel-orders")
    public PageResponse<ParcelOrderResponse> mine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return orders.findMine(page, size);
    }

    @Operation(summary = "Отменить объявление о посылке",
            description = "Автор или выбранный водитель. 200 ParcelOrderResponse, CANCELLED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (forbidden)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (publication_closed)")
    @PostMapping("/api/parcel-orders/{id}/cancel")
    public ParcelOrderResponse cancel(@PathVariable UUID id) {
        return orders.cancel(id);
    }
}
