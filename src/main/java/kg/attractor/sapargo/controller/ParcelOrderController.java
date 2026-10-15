package kg.attractor.sapargo.controller;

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

@RestController
public class ParcelOrderController {
    private final ParcelOrderService orders;

    public ParcelOrderController(ParcelOrderService orders) {
        this.orders = orders;
    }

    @PostMapping("/api/parcel-orders")
    @ResponseStatus(HttpStatus.CREATED)
    public ParcelOrderResponse create(@Valid @RequestBody ParcelOrderCreateRequest request) {
        return orders.create(request);
    }

    @GetMapping("/api/parcel-orders")
    public PageResponse<ParcelOrderResponse> search(
            @RequestParam(required = false) String fromLocalityKey,
            @RequestParam(required = false) String toLocalityKey,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return orders.search(fromLocalityKey, toLocalityKey, date, page, size);
    }

    @GetMapping("/api/parcel-orders/{id}")
    public ParcelOrderResponse findById(@PathVariable UUID id) {
        return orders.findById(id);
    }

    @GetMapping("/api/my/parcel-orders")
    public PageResponse<ParcelOrderResponse> mine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return orders.findMine(page, size);
    }

    @PostMapping("/api/parcel-orders/{id}/cancel")
    public ParcelOrderResponse cancel(@PathVariable UUID id) {
        return orders.cancel(id);
    }
}
