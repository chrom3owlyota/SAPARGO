package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.CargoRequestCreateRequest;
import kg.attractor.sapargo.dto.CargoRequestSearchRequest;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.service.CargoRequestService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/cargo-requests")
@Validated
public class CargoRequestController {

    private final CargoRequestService cargoRequestService;

    public CargoRequestController(CargoRequestService cargoRequestService) {
        this.cargoRequestService = cargoRequestService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CargoRequestCreatedResponse create(
            @Valid @RequestBody CargoRequestCreateRequest request
    ) {
        CargoRequest cargoRequest = cargoRequestService.create(request);

        return new CargoRequestCreatedResponse(
                cargoRequest.getId(),
                cargoRequest.getStatus()
        );
    }

    @GetMapping("/search")
    public List<CargoRequestSearchResponse> search(
            @RequestParam String fromLocalityKey,
            @RequestParam String toLocalityKey,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate departureDate,
            @RequestParam kg.attractor.sapargo.models.enums.VehicleType vehicleType
    ) {
        CargoRequestSearchRequest request = new CargoRequestSearchRequest(
                fromLocalityKey,
                toLocalityKey,
                departureDate,
                vehicleType
        );

        return cargoRequestService.search(request)
                .stream()
                .map(cargoRequest -> new CargoRequestSearchResponse(
                        cargoRequest.getId(),
                        cargoRequest.getFrom().getLabel(),
                        cargoRequest.getTo().getLabel(),
                        cargoRequest.getDepartureAt(),
                        cargoRequest.getCargoType(),
                        cargoRequest.getVehicleType(),
                        cargoRequest.getWeightKg(),
                        cargoRequest.getBudget(),
                        cargoRequest.getStatus()
                ))
                .toList();
    }

    public record CargoRequestCreatedResponse(
            UUID id,
            CargoRequestStatus status
    ) {
    }

    public record CargoRequestSearchResponse(
            UUID id,
            String from,
            String to,
            java.time.OffsetDateTime departureAt,
            String cargoType,
            kg.attractor.sapargo.models.enums.VehicleType vehicleType,
            java.math.BigDecimal weightKg,
            java.math.BigDecimal budget,
            CargoRequestStatus status
    ) {
    }


    @GetMapping("/my")
    public List<CargoRequestSearchResponse> findMyRequests() {
        return cargoRequestService.findMyRequests()
                .stream()
                .map(cargoRequest -> new CargoRequestSearchResponse(
                        cargoRequest.getId(),
                        cargoRequest.getFrom().getLabel(),
                        cargoRequest.getTo().getLabel(),
                        cargoRequest.getDepartureAt(),
                        cargoRequest.getCargoType(),
                        cargoRequest.getVehicleType(),
                        cargoRequest.getWeightKg(),
                        cargoRequest.getBudget(),
                        cargoRequest.getStatus()
                ))
                .toList();
    }

    @GetMapping("/{id}")
    public CargoRequestSearchResponse findById(@PathVariable UUID id) {
        CargoRequest cargoRequest = cargoRequestService.findById(id);

        return new CargoRequestSearchResponse(
                cargoRequest.getId(),
                cargoRequest.getFrom().getLabel(),
                cargoRequest.getTo().getLabel(),
                cargoRequest.getDepartureAt(),
                cargoRequest.getCargoType(),
                cargoRequest.getVehicleType(),
                cargoRequest.getWeightKg(),
                cargoRequest.getBudget(),
                cargoRequest.getStatus()
        );
    }
}
