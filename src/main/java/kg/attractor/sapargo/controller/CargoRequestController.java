package kg.attractor.sapargo.controller;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;
@RestController
public class CargoRequestController {
    private final PublicationService publications;
    public CargoRequestController(PublicationService publications) { this.publications = publications; }
    @PostMapping("/api/cargo-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public CargoRequestResponse create(@Valid @RequestBody CargoRequestCreateRequest request) { return publications.createCargo(request); }
    @GetMapping("/api/cargo-requests")
    public PageResponse<CargoRequestResponse> search(
            @RequestParam(required = false) String fromLocalityKey,
            @RequestParam(required = false) String toLocalityKey,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) VehicleType vehicleType, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return publications.searchCargo(fromLocalityKey, toLocalityKey, date, vehicleType, page, size);
    }
    @GetMapping("/api/cargo-requests/{id}")
    public CargoRequestResponse findById(@PathVariable UUID id) { return publications.getCargo(id); }
    @GetMapping("/api/my/cargo-requests")
    public PageResponse<CargoRequestResponse> mine(@RequestParam(required = false) String scope,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return publications.myCargo(MyScope.parse(scope), page, size);
    }
    @PostMapping("/api/cargo-requests/{id}/cancel")
    public CargoRequestResponse cancel(@PathVariable UUID id) { return publications.finishCargo(id, false); }
    @PostMapping("/api/cargo-requests/{id}/complete")
    public CargoRequestResponse complete(@PathVariable UUID id) { return publications.finishCargo(id, true); }
    
}
