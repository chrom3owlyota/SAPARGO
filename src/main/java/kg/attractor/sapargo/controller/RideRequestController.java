package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.RideRequestCreateRequest;
import kg.attractor.sapargo.dto.RideRequestResponse;
import kg.attractor.sapargo.dto.TelegramContactRequest;
import kg.attractor.sapargo.service.RideRequestService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
public class RideRequestController {
    private final RideRequestService rideRequests;

    public RideRequestController(RideRequestService rideRequests) {
        this.rideRequests = rideRequests;
    }

    @PostMapping("/api/ride-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public RideRequestResponse create(@Valid @RequestBody RideRequestCreateRequest request) {
        return rideRequests.create(request);
    }

    @GetMapping("/api/ride-requests")
    public PageResponse<RideRequestResponse> search(
            @RequestParam(required = false) String fromLocalityKey,
            @RequestParam(required = false) String toLocalityKey,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return rideRequests.search(fromLocalityKey, toLocalityKey, date, page, size);
    }

    @GetMapping("/api/ride-requests/{id}")
    public RideRequestResponse findById(@PathVariable UUID id) {
        return rideRequests.findById(id);
    }

    @GetMapping("/api/ride-requests/{id}/telegram-contact")
    public TelegramContactRequest telegram(@PathVariable UUID id) {
        return new TelegramContactRequest(rideRequests.getTelegramContact(id));
    }

    @PatchMapping("/api/ride-requests/{id}/telegram-contact")
    public TelegramContactRequest updateTelegram(@PathVariable UUID id, @RequestBody TelegramContactRequest request) {
        return new TelegramContactRequest(rideRequests.updateTelegramContact(id, request.telegramContact()));
    }

    @GetMapping("/api/my/ride-requests")
    public PageResponse<RideRequestResponse> mine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return rideRequests.findMine(page, size);
    }

    @PostMapping("/api/ride-requests/{id}/cancel")
    public RideRequestResponse cancel(@PathVariable UUID id) {
        return rideRequests.cancel(id);
    }


    @PostMapping("/api/ride-requests/{id}/complete")
    public RideRequestResponse complete(@PathVariable UUID id) {
        return rideRequests.complete(id);
    }
}
