
package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.RideOfferCreateRequest;
import kg.attractor.sapargo.dto.RideOfferResponse;
import kg.attractor.sapargo.dto.TransportContactsResponse;
import kg.attractor.sapargo.service.RideOfferService;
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
public class RideOfferController {

    private final RideOfferService rideOfferService;

    public RideOfferController(RideOfferService rideOfferService) {
        this.rideOfferService = rideOfferService;
    }

    @PostMapping("/ride-requests/{rideRequestId}/offers")
    @ApiResponse(responseCode = "201", description = "Предложение по заявке пассажира создано", useReturnTypeSchema = true)
    public ResponseEntity<RideOfferResponse> create(
            @PathVariable UUID rideRequestId,
            @Valid @RequestBody RideOfferCreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(rideOfferService.create(rideRequestId, request));
    }

    @GetMapping("/ride-requests/{rideRequestId}/offers")
    public PageResponse<RideOfferResponse> findByRideRequest(
            @PathVariable UUID rideRequestId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return rideOfferService.findByRideRequest(rideRequestId, page, size);
    }

    @GetMapping("/my/ride-offers")
    public PageResponse<RideOfferResponse> findMine(
            @RequestParam(required = false) String scope,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return rideOfferService.findMine(MyScope.parse(scope), page, size);
    }

    @GetMapping("/ride-offers/{id}")
    public RideOfferResponse findById(@PathVariable UUID id) {
        return rideOfferService.findById(id);
    }

    @PostMapping("/ride-offers/{id}/accept")
    public RideOfferResponse accept(@PathVariable UUID id) {
        return rideOfferService.accept(id);
    }

    @PostMapping("/ride-offers/{id}/withdraw")
    public RideOfferResponse withdraw(@PathVariable UUID id) {
        return rideOfferService.withdraw(id);
    }

    @GetMapping("/ride-requests/{rideRequestId}/contacts")
    public TransportContactsResponse getContacts(
            @PathVariable UUID rideRequestId
    ) {
        return rideOfferService.getContacts(rideRequestId);
    }
}
