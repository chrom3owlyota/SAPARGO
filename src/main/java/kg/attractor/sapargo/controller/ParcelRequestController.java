package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ParcelCreateRequest;
import kg.attractor.sapargo.dto.ParcelRequestResponse;
import kg.attractor.sapargo.dto.PriceRequest;
import kg.attractor.sapargo.dto.TransportContactsResponse;
import kg.attractor.sapargo.service.ParcelRequestService;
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

@RestController
@RequestMapping("/api")
public class ParcelRequestController {
    private final ParcelRequestService parcelRequestService;

    public ParcelRequestController(ParcelRequestService parcelRequestService) {
        this.parcelRequestService = parcelRequestService;
    }

    @PostMapping("/trips/{tripId}/parcel-requests")
    @ApiResponse(responseCode = "201", description = "Запрос на отправку посылки создан", useReturnTypeSchema = true)
    public ResponseEntity<ParcelRequestResponse> create(@PathVariable UUID tripId,
                                                        @Valid @RequestBody ParcelCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(parcelRequestService.create(tripId, request));
    }

    @GetMapping("/trips/{tripId}/parcel-requests")
    public PageResponse<ParcelRequestResponse> findByTrip(@PathVariable UUID tripId,
                                                          @RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(defaultValue = "20") int size) {
        return parcelRequestService.findByTrip(tripId, page, size);
    }

    @GetMapping("/my/parcel-requests")
    public PageResponse<ParcelRequestResponse> findMine(@RequestParam(required = false) String scope,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return parcelRequestService.findMine(MyScope.parse(scope), page, size);
    }

    @GetMapping("/parcel-requests/{id}")
    public ParcelRequestResponse findById(@PathVariable UUID id) {
        return parcelRequestService.findById(id);
    }

    @PostMapping("/parcel-requests/{id}/quote")
    public ParcelRequestResponse quote(@PathVariable UUID id, @Valid @RequestBody PriceRequest request) {
        return parcelRequestService.quote(id, request);
    }

    @PostMapping("/parcel-requests/{id}/accept")
    public ParcelRequestResponse accept(@PathVariable UUID id) {
        return parcelRequestService.accept(id);
    }

    @PostMapping("/parcel-requests/{id}/reject")
    public ParcelRequestResponse reject(@PathVariable UUID id) {
        return parcelRequestService.reject(id);
    }

    @PostMapping("/parcel-requests/{id}/cancel")
    public ParcelRequestResponse cancel(@PathVariable UUID id) {
        return parcelRequestService.cancel(id);
    }

    @GetMapping("/parcel-requests/{id}/contacts")
    public TransportContactsResponse getContacts(@PathVariable UUID id) {
        return parcelRequestService.getContacts(id);
    }
}