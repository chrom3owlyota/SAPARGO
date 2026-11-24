package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@Tag(name = "Поездки")
@RestController
public class TripController {
    private static final Pattern INTEGER_FILTER = Pattern.compile("[0-9]+");
    private static final Pattern MONEY_FILTER = Pattern.compile("[0-9]+(?:\\.[0-9]{1,2})?");

    private final PublicationService publications;

    public TripController(PublicationService publications) {
        this.publications = publications;
    }

    @Operation(summary = "Опубликовать поездку",
            description = "Водитель с телефоном. TripCreateRequest. 201 TripResponse.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (vehicle_required, phone_required)")
    @PostMapping("/api/trips")
    @ResponseStatus(HttpStatus.CREATED)
    public TripResponse create(@Valid @RequestBody TripCreateRequest request) {
        return publications.createTrip(request);
    }

    @Operation(summary = "Изменить поездку",
            description = "Только водитель-автор. Тело как при публикации, поля проверяются заново. "
                    + "Доступно для опубликованной будущей поездки без подтверждённых пассажиров и посылок.")
    @ApiResponse(responseCode = "200", description = "Обновлённая поездка", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "publication_locked — исполнитель уже выбран или есть подтверждённые участники; publication_closed — объявление завершено, отменено или истекло")
    @PutMapping("/api/trips/{id}")
    public TripResponse update(@PathVariable UUID id, @Valid @RequestBody TripCreateRequest request) {
        return publications.updateTrip(id, request);
    }

    @Operation(summary = "Найти поездки",
            description = "Все. фильтры поиска. 200 страница TripResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/api/trips")
    public PageResponse<TripResponse> search(
            @RequestParam(required = false) String fromLocalityKey,
            @RequestParam(required = false) String toLocalityKey,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "passenger") String mode,
            @RequestParam(required = false) String minSeats,
            @RequestParam(required = false) String maxPrice,
            @RequestParam(required = false) String vehicleType,
            @RequestParam(required = false) String allowsAnimals,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return publications.searchTrips(fromLocalityKey, toLocalityKey, date, mode,
                parseMinSeats(minSeats), parseMaxPrice(maxPrice), parseVehicleType(vehicleType), parseAllowsAnimals(allowsAnimals), page, size);
    }

    @Operation(summary = "Открыть поездку",
            description = "Все. ID поездки. 200 TripResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/trips/{id}")
    public TripResponse findById(@PathVariable UUID id) {
        return publications.getTrip(id);
    }

    @Operation(summary = "Посмотреть свои поездки",
            description = "Вошедший. scope/page/size. 200 страница своих TripResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @ApiResponse(responseCode = "401", description = "Требуется вход (authentication_required)")
    @GetMapping("/api/my/trips")
    public PageResponse<TripResponse> mine(@RequestParam(required = false) String scope,
                                           @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return publications.myTrips(MyScope.parse(scope), page, size);
    }

    @Operation(summary = "Отменить поездку",
            description = "Только водитель. 200 TripResponse, status=CANCELLED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state)")
    @PostMapping("/api/trips/{id}/cancel")
    public TripResponse cancel(@PathVariable UUID id) {
        return publications.finishTrip(id, false);
    }

    @Operation(summary = "Завершить поездку",
            description = "Только водитель. 200 TripResponse, status=COMPLETED.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state)")
    @PostMapping("/api/trips/{id}/complete")
    public TripResponse complete(@PathVariable UUID id) {
        return publications.finishTrip(id, true);
    }

    @Operation(summary = "Изменить количество мест",
            description = "Только водитель этой поездки. SeatsUpdateRequest. 200 TripResponse с новыми offeredSeats/availableSeats.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (seats_below_confirmed, publication_closed, price_required)")
    @PatchMapping("/api/trips/{id}/seats")
    public TripResponse seats(@PathVariable UUID id, @Valid @RequestBody SeatsUpdateRequest request) {
        return publications.changeSeats(id, request.offeredSeats().intValueExact());
    }

    private static Integer parseMinSeats(String value) {
        if (value == null) return null;
        if (!INTEGER_FILTER.matcher(value).matches()) throw invalidFilter();
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 1) throw invalidFilter();
            return parsed;
        } catch (NumberFormatException exception) {
            throw invalidFilter();
        }
    }

    private static BigDecimal parseMaxPrice(String value) {
        if (value == null) return null;
        if (!MONEY_FILTER.matcher(value).matches()) throw invalidFilter();
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw invalidFilter();
        }
    }

    private static VehicleType parseVehicleType(String value) {
        if (value == null) return null;
        try {
            return VehicleType.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw invalidFilter();
        }
    }

    private static Boolean parseAllowsAnimals(String value) {
        if (value == null) return null;
        if ("true".equals(value)) return true;
        if ("false".equals(value)) return false;
        throw invalidFilter();
    }

    private static ApiException invalidFilter() {
        return new ApiException(HttpStatus.BAD_REQUEST, "invalid_request", Map.of());
    }
}


