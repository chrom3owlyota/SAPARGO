package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.FreeTransportCreateRequest;
import kg.attractor.sapargo.dto.FreeTransportResponse;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.models.enums.FreeTransportMode;
import kg.attractor.sapargo.service.FreeTransportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@Tag(name = "Свободный транспорт")
@RestController
public class FreeTransportController {
    private final FreeTransportService transports;

    public FreeTransportController(FreeTransportService transports) {
        this.transports = transports;
    }

    @Operation(summary = "Опубликовать свободный транспорт",
            description = "Вошедший с автомобилем и телефоном. FreeTransportCreateRequest. 201 FreeTransportResponse, OPEN.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed, invalid_request)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (vehicle_required, phone_required)")
    @PostMapping("/api/free-transports")
    @ResponseStatus(HttpStatus.CREATED)
    public FreeTransportResponse create(@Valid @RequestBody FreeTransportCreateRequest request) {
        return transports.create(request);
    }

    @Operation(summary = "Изменить свободный транспорт",
            description = "Только водитель-автор. Тело как при публикации, поля проверяются заново. Доступно, пока заявка клиента не принята.")
    @ApiResponse(responseCode = "200", description = "Обновлённое объявление", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "publication_locked — заявка клиента уже принята; publication_closed — объявление завершено, снято или истекло")
    @PutMapping("/api/free-transports/{id}")
    public FreeTransportResponse update(@PathVariable UUID id, @Valid @RequestBody FreeTransportCreateRequest request) {
        return transports.update(id, request);
    }

    @Operation(summary = "Найти свободный транспорт",
            description = "Все. mode, fromLocalityKey, toLocalityKey, areaLocalityKey, date, vehicleType, minSeats, maxPrice, page, size. 200 страница FreeTransportResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/api/free-transports")
    public PageResponse<FreeTransportResponse> search(
            @RequestParam(required = false) FreeTransportMode mode,
            @RequestParam(required = false) String fromLocalityKey,
            @RequestParam(required = false) String toLocalityKey,
            @RequestParam(required = false) String areaLocalityKey,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String vehicleType,
            @RequestParam(required = false) String minSeats,
            @RequestParam(required = false) String maxPrice,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        vehicleType = SearchFilterValues.code(vehicleType);
        if (minSeats == null && maxPrice == null) return transports.search(mode, fromLocalityKey, toLocalityKey, areaLocalityKey,
                date, vehicleType, page, size);
        return transports.search(mode, fromLocalityKey, toLocalityKey, areaLocalityKey, date, vehicleType, SearchFilterValues.minSeats(minSeats), SearchFilterValues.maxPrice(maxPrice), page, size);
    }

    @Operation(summary = "Посмотреть объявление о транспорте",
            description = "Все, включая снятую или просроченную публикацию. 200 FreeTransportResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/free-transports/{id}")
    public FreeTransportResponse findById(@PathVariable UUID id) {
        return transports.findById(id);
    }

    @Operation(summary = "Получить свои объявления о транспорте",
            description = "Вошедший. scope, page, size. 200 страница собственных FreeTransportResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/api/my/free-transports")
    public PageResponse<FreeTransportResponse> mine(@RequestParam(required = false) String scope,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return transports.findMine(MyScope.parse(scope), page, size);
    }

    @Operation(summary = "Снять свободный транспорт с публикации",
            description = "Только автор. 200 FreeTransportResponse, WITHDRAWN.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (forbidden)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (publication_closed)")
    @PostMapping("/api/free-transports/{id}/withdraw")
    public FreeTransportResponse withdraw(@PathVariable UUID id) {
        return transports.withdraw(id);
    }

    @Operation(summary = "Получить объявления водителя о транспорте",
            description = "Действующие объявления водителя, публичная страница с `page` и `size`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/users/{id}/free-transports")
    public PageResponse<FreeTransportResponse> forDriver(@PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return transports.findByDriver(id, page, size);
    }
}
