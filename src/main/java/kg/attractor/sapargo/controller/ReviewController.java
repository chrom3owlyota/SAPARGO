package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.ReviewService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;
import static kg.attractor.sapargo.models.enums.ReviewType.*;

@Tag(name = "Отзывы")
@RestController
@RequestMapping("/api")
public class ReviewController {
    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @Operation(summary = "Оставить отзыв о поездке пассажира",
            description = "Пассажир или водитель. Созданный отзыв, 201.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @PostMapping("/passenger-requests/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse passenger(@PathVariable UUID id, @Valid @RequestBody ReviewCreateRequest request) {
        return reviews.create(PASSENGER, id, request);
    }

    @Operation(summary = "Оставить отзыв о доставке в поездке",
            description = "Отправитель или водитель. Созданный отзыв, 201.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @PostMapping("/parcel-requests/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse parcel(@PathVariable UUID id, @Valid @RequestBody ReviewCreateRequest request) {
        return reviews.create(PARCEL, id, request);
    }

    @Operation(summary = "Оставить отзыв о перевозке груза",
            description = "Клиент или выбранный водитель. Созданный отзыв, 201.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @PostMapping("/cargo-requests/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse cargo(@PathVariable UUID id, @Valid @RequestBody ReviewCreateRequest request) {
        return reviews.create(CARGO, id, request);
    }

    @Operation(summary = "Проверить возможность отзыва о поездке",
            description = "Пассажир или водитель. Возможность оставить отзыв и свой отзыв.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/passenger-requests/{id}/review")
    public ReviewStateResponse passengerState(@PathVariable UUID id) {
        return reviews.state(PASSENGER, id);
    }

    @Operation(summary = "Проверить возможность отзыва о доставке в поездке",
            description = "Отправитель или водитель. Возможность оставить отзыв и свой отзыв.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/parcel-requests/{id}/review")
    public ReviewStateResponse parcelState(@PathVariable UUID id) {
        return reviews.state(PARCEL, id);
    }

    @Operation(summary = "Проверить возможность отзыва о перевозке груза",
            description = "Клиент или выбранный водитель. Возможность оставить отзыв и свой отзыв.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/cargo-requests/{id}/review")
    public ReviewStateResponse cargoState(@PathVariable UUID id) {
        return reviews.state(CARGO, id);
    }


    @Operation(summary = "Оставить отзыв о заказе транспорта",
            description = "Клиент или водитель, после завершения. 201 ReviewResponse.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @PostMapping("/free-transport-requests/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse freeTransport(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewCreateRequest request) {
        return reviews.create(FREE_TRANSPORT, id, request);
    }

    @Operation(summary = "Оставить отзыв о доставке отдельной посылки",
            description = "Отправитель или выбранный водитель, после завершения. 201 ReviewResponse.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @PostMapping("/parcel-orders/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse parcelOrder(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewCreateRequest request) {
        return reviews.create(PARCEL_ORDER, id, request);
    }

    @Operation(summary = "Оставить отзыв по заявке пассажира",
            description = "Пассажир или выбранный водитель, после завершения. 201 ReviewResponse.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @PostMapping("/ride-requests/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse ride(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewCreateRequest request) {
        return reviews.create(RIDE, id, request);
    }

    @Operation(summary = "Проверить возможность отзыва о заказе транспорта",
            description = "Клиент или водитель. 200 ReviewStateResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/free-transport-requests/{id}/review")
    public ReviewStateResponse freeTransportState(@PathVariable UUID id) {
        return reviews.state(FREE_TRANSPORT, id);
    }

    @Operation(summary = "Проверить возможность отзыва об отдельной посылке",
            description = "Отправитель или выбранный водитель. 200 ReviewStateResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/parcel-orders/{id}/review")
    public ReviewStateResponse parcelOrderState(@PathVariable UUID id) {
        return reviews.state(PARCEL_ORDER, id);
    }

    @Operation(summary = "Проверить возможность отзыва по заявке пассажира",
            description = "Пассажир или выбранный водитель. 200 ReviewStateResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/ride-requests/{id}/review")
    public ReviewStateResponse rideState(@PathVariable UUID id) {
        return reviews.state(RIDE, id);
    }


    @Operation(summary = "Получить отзывы о пользователе",
            description = "Все. Отзывы о пользователе и рейтинг.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/users/{id}/reviews")
    public ReviewPageResponse received(@PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return reviews.received(id, page, size);
    }

    @Operation(summary = "Получить рейтинги нескольких пользователей",
            description = "Все. Рейтинги пользователей, до 50 ID.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/reviews/ratings")
    public List<UserRatingResponse> ratings(@RequestParam List<UUID> userIds) {
        return reviews.ratings(userIds);
    }
}
