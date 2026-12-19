package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.RideRequestCreateRequest;
import kg.attractor.sapargo.dto.RideRequestResponse;
import kg.attractor.sapargo.dto.TelegramContactRequest;
import kg.attractor.sapargo.models.enums.RideSort;
import kg.attractor.sapargo.service.RideRequestService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@Tag(name = "Поиск водителя")
@RestController
public class RideRequestController {
    private final RideRequestService rideRequests;

    public RideRequestController(RideRequestService rideRequests) {
        this.rideRequests = rideRequests;
    }

    @Operation(summary = "Опубликовать заявку пассажира",
            description = "Вошедший с телефоном. RideRequestCreateRequest. 201 RideRequestResponse, OPEN.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed, invalid_request)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (phone_required)")
    @PostMapping("/api/ride-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public RideRequestResponse create(@Valid @RequestBody RideRequestCreateRequest request) {
        return rideRequests.create(request);
    }

    @Operation(summary = "Изменить заявку пассажира",
            description = "Только автор. Тело как при публикации, поля проверяются заново. Доступно, пока водитель не выбран.")
    @ApiResponse(responseCode = "200", description = "Обновлённая заявка", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "publication_locked - исполнитель уже выбран; publication_closed - объявление завершено, отменено или истекло")
    @PutMapping("/api/ride-requests/{id}")
    public RideRequestResponse update(@PathVariable UUID id, @Valid @RequestBody RideRequestCreateRequest request) {
        return rideRequests.update(id, request);
    }

    @Operation(summary = "Найти заявки пассажиров",
            description = "Все. fromLocalityKey, toLocalityKey, date, minSeats (число пассажиров от), maxPrice, vehicleType, sort, page, size. sort: DEPARTURE (по умолчанию, сначала ближайшие, поднятые выше), PUBLISHED (сначала новые), PASSENGERS_DESC (сначала больше пассажиров), PASSENGERS_ASC (сначала меньше). При равных значениях порядок задаёт дата поездки и идентификатор, поэтому страницы не повторяются. 200 страница RideRequestResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/api/ride-requests")
    public PageResponse<RideRequestResponse> search(
            @RequestParam(required = false) String fromLocalityKey,
            @RequestParam(required = false) String toLocalityKey,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String minSeats,
            @RequestParam(required = false) String maxPrice,
            @RequestParam(required = false) String vehicleType,
            @RequestParam(required = false) RideSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        vehicleType = SearchFilterValues.code(vehicleType);
        if (minSeats == null && maxPrice == null && vehicleType == null && sort == null) return rideRequests.search(fromLocalityKey, toLocalityKey, date, page, size);
        return rideRequests.search(fromLocalityKey, toLocalityKey, date, SearchFilterValues.minSeats(minSeats), SearchFilterValues.maxPrice(maxPrice), vehicleType, sort, page, size);
    }

    @Operation(summary = "Открыть заявку пассажира",
            description = "Все. 200 RideRequestResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/ride-requests/{id}")
    public RideRequestResponse findById(@PathVariable UUID id) {
        return rideRequests.findById(id);
    }

    @Operation(summary = "Получить контакт Telegram по заявке",
            description = "Приватный контакт своей заявки. Доступ проверяется по владельцу.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/api/ride-requests/{id}/telegram-contact")
    public TelegramContactRequest telegram(@PathVariable UUID id) {
        return new TelegramContactRequest(rideRequests.getTelegramContact(id));
    }

    @Operation(summary = "Изменить контакт Telegram",
            description = "Владелец открытой заявки может изменить контакт Telegram.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PatchMapping("/api/ride-requests/{id}/telegram-contact")
    public TelegramContactRequest updateTelegram(@PathVariable UUID id, @RequestBody TelegramContactRequest request) {
        return new TelegramContactRequest(rideRequests.updateTelegramContact(id, request.telegramContact()));
    }

    @Operation(summary = "Посмотреть свои заявки пассажира",
            description = "Вошедший. page, size. 200 страница своих RideRequestResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/api/my/ride-requests")
    public PageResponse<RideRequestResponse> mine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return rideRequests.findMine(page, size);
    }

    @Operation(summary = "Отменить заявку пассажира",
            description = "Пассажир или выбранный водитель. 200 RideRequestResponse, CANCELLED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @ApiResponse(responseCode = "403", description = "Доступ запрещён (forbidden)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (publication_closed)")
    @PostMapping("/api/ride-requests/{id}/cancel")
    public RideRequestResponse cancel(@PathVariable UUID id) {
        return rideRequests.cancel(id);
    }


    @Operation(summary = "Завершить заказ пассажира",
            description = "Выбранный водитель завершает перевозку. 200 RideRequestResponse со статусом COMPLETED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "403", description = "Доступ запрещён")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна")
    @PostMapping("/api/ride-requests/{id}/complete")
    public RideRequestResponse complete(@PathVariable UUID id) {
        return rideRequests.complete(id);
    }
}
