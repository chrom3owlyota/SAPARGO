package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AnimalRequestCreateRequest;
import kg.attractor.sapargo.dto.AnimalCountRequest;
import kg.attractor.sapargo.service.CargoRequestService;
import kg.attractor.sapargo.dto.CargoRequestResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
public class AnimalRequestController {
    private final PublicationService publications;

    private final CargoRequestService cargo;

    public AnimalRequestController(PublicationService publications, CargoRequestService cargo) {
        this.cargo = cargo;
        this.publications = publications;
    }

    @PostMapping("/api/animal-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public CargoRequestResponse create(@Valid @RequestBody AnimalRequestCreateRequest request) {
        return publications.createAnimalRequest(request);
    }

    @PatchMapping("/api/animal-requests/{id}/count")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateCount(@PathVariable UUID id, @Valid @RequestBody AnimalCountRequest request) {
        cargo.updateAnimalCount(id, request.animalCount().intValueExact());
    }

    @GetMapping("/api/animal-requests")
    public PageResponse<CargoRequestResponse> search(
            @RequestParam(required = false) String fromLocalityKey,
            @RequestParam(required = false) String toLocalityKey,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) VehicleType vehicleType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return publications.searchAnimals(fromLocalityKey, toLocalityKey, date, vehicleType, page, size);
    }

    @GetMapping("/api/animal-requests/{id}")
    public CargoRequestResponse findById(@PathVariable UUID id) {
        return publications.getAnimalRequest(id);
    }

    @GetMapping("/api/my/animal-requests")
    public PageResponse<CargoRequestResponse> mine(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return publications.myAnimals(page, size);
    }

    @PostMapping("/api/animal-requests/{id}/cancel")
    public CargoRequestResponse cancel(@PathVariable UUID id) {
        CargoRequestResponse request = publications.getAnimalRequest(id);
        return publications.finishCargo(request.id(), false);
    }

    @PostMapping("/api/animal-requests/{id}/complete")
    public CargoRequestResponse complete(@PathVariable UUID id) {
        CargoRequestResponse request = publications.getAnimalRequest(id);
        return publications.finishCargo(request.id(), true);
    }
}
