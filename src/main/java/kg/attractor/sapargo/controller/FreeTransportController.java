package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.FreeTransportCreateRequest;
import kg.attractor.sapargo.dto.FreeTransportResponse;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.models.enums.FreeTransportMode;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.service.FreeTransportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
public class FreeTransportController {
    private final FreeTransportService transports;

    public FreeTransportController(FreeTransportService transports) {
        this.transports = transports;
    }

    @PostMapping("/api/free-transports")
    @ResponseStatus(HttpStatus.CREATED)
    public FreeTransportResponse create(@Valid @RequestBody FreeTransportCreateRequest request) {
        return transports.create(request);
    }

    @GetMapping("/api/free-transports")
    public PageResponse<FreeTransportResponse> search(
            @RequestParam(required = false) FreeTransportMode mode,
            @RequestParam(required = false) String fromLocalityKey,
            @RequestParam(required = false) String toLocalityKey,
            @RequestParam(required = false) String areaLocalityKey,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) VehicleType vehicleType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return transports.search(mode, fromLocalityKey, toLocalityKey, areaLocalityKey,
                date, vehicleType, page, size);
    }

    @GetMapping("/api/free-transports/{id}")
    public FreeTransportResponse findById(@PathVariable UUID id) {
        return transports.findById(id);
    }

    @GetMapping("/api/my/free-transports")
    public PageResponse<FreeTransportResponse> mine(@RequestParam(required = false) String scope,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return transports.findMine(MyScope.parse(scope), page, size);
    }

    @PostMapping("/api/free-transports/{id}/withdraw")
    public FreeTransportResponse withdraw(@PathVariable UUID id) {
        return transports.withdraw(id);
    }

    @GetMapping("/api/users/{id}/free-transports")
    public PageResponse<FreeTransportResponse> forDriver(@PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return transports.findByDriver(id, page, size);
    }
}
