package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.ReviewService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;
import static kg.attractor.sapargo.models.enums.ReviewType.*;

@RestController
@RequestMapping("/api")
public class ReviewController {
    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @PostMapping("/passenger-requests/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse passenger(@PathVariable UUID id, @Valid @RequestBody ReviewCreateRequest request) {
        return reviews.create(PASSENGER, id, request);
    }

    @PostMapping("/parcel-requests/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse parcel(@PathVariable UUID id, @Valid @RequestBody ReviewCreateRequest request) {
        return reviews.create(PARCEL, id, request);
    }

    @PostMapping("/cargo-requests/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse cargo(@PathVariable UUID id, @Valid @RequestBody ReviewCreateRequest request) {
        return reviews.create(CARGO, id, request);
    }

    @GetMapping("/passenger-requests/{id}/review")
    public ReviewStateResponse passengerState(@PathVariable UUID id) {
        return reviews.state(PASSENGER, id);
    }

    @GetMapping("/parcel-requests/{id}/review")
    public ReviewStateResponse parcelState(@PathVariable UUID id) {
        return reviews.state(PARCEL, id);
    }

    @GetMapping("/cargo-requests/{id}/review")
    public ReviewStateResponse cargoState(@PathVariable UUID id) {
        return reviews.state(CARGO, id);
    }


    @PostMapping("/free-transport-requests/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse freeTransport(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewCreateRequest request) {
        return reviews.create(FREE_TRANSPORT, id, request);
    }

    @PostMapping("/parcel-orders/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse parcelOrder(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewCreateRequest request) {
        return reviews.create(PARCEL_ORDER, id, request);
    }

    @PostMapping("/ride-requests/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse ride(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewCreateRequest request) {
        return reviews.create(RIDE, id, request);
    }

    @GetMapping("/free-transport-requests/{id}/review")
    public ReviewStateResponse freeTransportState(@PathVariable UUID id) {
        return reviews.state(FREE_TRANSPORT, id);
    }

    @GetMapping("/parcel-orders/{id}/review")
    public ReviewStateResponse parcelOrderState(@PathVariable UUID id) {
        return reviews.state(PARCEL_ORDER, id);
    }

    @GetMapping("/ride-requests/{id}/review")
    public ReviewStateResponse rideState(@PathVariable UUID id) {
        return reviews.state(RIDE, id);
    }


    @GetMapping("/users/{id}/reviews")
    public ReviewPageResponse received(@PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return reviews.received(id, page, size);
    }

    @GetMapping("/reviews/ratings")
    public List<UserRatingResponse> ratings(@RequestParam List<UUID> userIds) {
        return reviews.ratings(userIds);
    }
}
