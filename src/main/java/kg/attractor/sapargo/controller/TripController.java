package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.LocationResponse;
import kg.attractor.sapargo.dto.TripCreateRequest;
import kg.attractor.sapargo.dto.TripResponse;
import kg.attractor.sapargo.dto.TripSearchRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.service.TripService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/trips")
public class TripController {

    private final TripService tripService;

    public TripController(TripService tripService) {
        this.tripService = tripService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TripResponse create(@Valid @RequestBody TripCreateRequest request) {
        Trip trip = tripService.create(request);

        return new TripResponse(
                trip.getId(),
                trip.getDriver().getId(),
                trip.getVehicle().getId(),
                toResponse(trip.getFrom()),
                toResponse(trip.getTo()),
                trip.getDepartureAt(),
                trip.getOfferedSeats(),
                trip.isAllowsParcels(),
                trip.isAllowsBaggage(),
                trip.getComment(),
                trip.getPricePerPassenger(),
                trip.getStatus(),
                trip.getCreatedAt(),
                trip.getUpdatedAt()
        );
    }

    @GetMapping
    public List<TripResponse> search(
            @RequestParam String fromLocalityKey,
            @RequestParam String toLocalityKey,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate departureDate,
            @RequestParam(defaultValue = "false") boolean parcelsOnly
    ) {
        TripSearchRequest request = new TripSearchRequest(
                fromLocalityKey,
                toLocalityKey,
                departureDate,
                parcelsOnly
        );

        return tripService.search(request)
                .stream()
                .map(trip -> new TripResponse(
                        trip.getId(),
                        trip.getDriver().getId(),
                        trip.getVehicle().getId(),
                        toResponse(trip.getFrom()),
                        toResponse(trip.getTo()),
                        trip.getDepartureAt(),
                        trip.getOfferedSeats(),
                        trip.isAllowsParcels(),
                        trip.isAllowsBaggage(),
                        trip.getComment(),
                        trip.getPricePerPassenger(),
                        trip.getStatus(),
                        trip.getCreatedAt(),
                        trip.getUpdatedAt()
                ))
                .toList();
    }

    @GetMapping("/my")
    public List<TripResponse> findMyTrips() {
        return tripService.findMyTrips()
                .stream()
                .map(trip -> new TripResponse(
                        trip.getId(),
                        trip.getDriver().getId(),
                        trip.getVehicle().getId(),
                        toResponse(trip.getFrom()),
                        toResponse(trip.getTo()),
                        trip.getDepartureAt(),
                        trip.getOfferedSeats(),
                        trip.isAllowsParcels(),
                        trip.isAllowsBaggage(),
                        trip.getComment(),
                        trip.getPricePerPassenger(),
                        trip.getStatus(),
                        trip.getCreatedAt(),
                        trip.getUpdatedAt()
                ))
                .toList();
    }

    private LocationResponse toResponse(Location location) {
        return new LocationResponse(
                location.getLabel(),
                location.getLatitude(),
                location.getLongitude(),
                location.getLocalityKey(),
                location.getLocalityName()
        );
    }

    @GetMapping("/{id}")
    public TripResponse findById(@PathVariable java.util.UUID id) {
        Trip trip = tripService.findById(id);

        return new TripResponse(
                trip.getId(),
                trip.getDriver().getId(),
                trip.getVehicle().getId(),
                toResponse(trip.getFrom()),
                toResponse(trip.getTo()),
                trip.getDepartureAt(),
                trip.getOfferedSeats(),
                trip.isAllowsParcels(),
                trip.isAllowsBaggage(),
                trip.getComment(),
                trip.getPricePerPassenger(),
                trip.getStatus(),
                trip.getCreatedAt(),
                trip.getUpdatedAt()
        );
    }
}