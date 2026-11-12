package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.CargoOfferCreateRequest;
import kg.attractor.sapargo.dto.CargoOfferResponse;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.TransportContactsResponse;
import kg.attractor.sapargo.service.CargoOfferService;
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
public class CargoOfferController {
    private final CargoOfferService cargoOfferService;

    public CargoOfferController(CargoOfferService cargoOfferService) {
        this.cargoOfferService = cargoOfferService;
    }

    @PostMapping("/cargo-requests/{cargoRequestId}/offers")
    @ApiResponse(responseCode = "201", description = "Предложение по грузу создано", useReturnTypeSchema = true)
    public ResponseEntity<CargoOfferResponse> create(@PathVariable UUID cargoRequestId,
                                                     @Valid @RequestBody CargoOfferCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cargoOfferService.create(cargoRequestId, request));
    }

    @GetMapping("/cargo-requests/{cargoRequestId}/offers")
    public PageResponse<CargoOfferResponse> findByCargoRequest(@PathVariable UUID cargoRequestId,
                                                               @RequestParam(defaultValue = "0") int page,
                                                               @RequestParam(defaultValue = "20") int size) {
        return cargoOfferService.findByCargoRequest(cargoRequestId, page, size);
    }

    @GetMapping("/my/cargo-offers")
    public PageResponse<CargoOfferResponse> findMine(@RequestParam(required = false) String scope,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return cargoOfferService.findMine(MyScope.parse(scope), page, size);
    }

    @GetMapping("/cargo-offers/{id}")
    public CargoOfferResponse findById(@PathVariable UUID id) {
        return cargoOfferService.findById(id);
    }

    @PostMapping("/cargo-offers/{id}/accept")
    public CargoOfferResponse accept(@PathVariable UUID id) {
        return cargoOfferService.accept(id);
    }

    @PostMapping("/cargo-offers/{id}/withdraw")
    public CargoOfferResponse withdraw(@PathVariable UUID id) {
        return cargoOfferService.withdraw(id);
    }

    @GetMapping("/cargo-offers/{id}/contacts")
    public TransportContactsResponse getContacts(@PathVariable UUID id) {
        return cargoOfferService.getContacts(id);
    }
}