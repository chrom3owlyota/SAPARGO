package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.ParcelOfferService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api")
public class ParcelOfferController {
    private final ParcelOfferService offers;

    public ParcelOfferController(ParcelOfferService offers) {
        this.offers = offers;
    }

    @PostMapping("/parcel-orders/{parcelOrderId}/offers")
    @ApiResponse(responseCode = "201", description = "Предложение по посылке создано", useReturnTypeSchema = true)
    public ResponseEntity<ParcelOfferResponse> create(@PathVariable UUID parcelOrderId,
                                                       @Valid @RequestBody ParcelOfferCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(offers.create(parcelOrderId, request));
    }

    @GetMapping("/parcel-orders/{parcelOrderId}/offers")
    public PageResponse<ParcelOfferResponse> findByParcelOrder(@PathVariable UUID parcelOrderId,
                                                                 @RequestParam(defaultValue = "0") int page,
                                                                 @RequestParam(defaultValue = "20") int size) {
        return offers.findByParcelOrder(parcelOrderId, page, size);
    }

    @GetMapping("/my/parcel-offers")
    public PageResponse<ParcelOfferResponse> findMine(@RequestParam(required = false) String scope,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return offers.findMine(MyScope.parse(scope), page, size);
    }

    @GetMapping("/parcel-offers/{id}")
    public ParcelOfferResponse findById(@PathVariable UUID id) {
        return offers.findById(id);
    }

    @PostMapping("/parcel-offers/{id}/accept")
    public ParcelOfferResponse accept(@PathVariable UUID id) {
        return offers.accept(id);
    }

    @PostMapping("/parcel-offers/{id}/withdraw")
    public ParcelOfferResponse withdraw(@PathVariable UUID id) {
        return offers.withdraw(id);
    }

    @GetMapping("/parcel-offers/{id}/contacts")
    public TransportContactsResponse contacts(@PathVariable UUID id) {
        return offers.getContacts(id);
    }

    @PostMapping("/parcel-orders/{parcelOrderId}/complete")
    public ParcelOfferResponse complete(@PathVariable UUID parcelOrderId) {
        return offers.complete(parcelOrderId);
    }
}
