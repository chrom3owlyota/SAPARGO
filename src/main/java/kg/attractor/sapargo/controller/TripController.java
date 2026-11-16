package kg.attractor.sapargo.controller;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.dto.MyScope;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@RestController
public class TripController {
    private static final Pattern INTEGER_FILTER = Pattern.compile("[0-9]+");
    private static final Pattern MONEY_FILTER = Pattern.compile("[0-9]+(?:\\.[0-9]{1,2})?");

    private final PublicationService publications;

    public TripController(PublicationService publications) {
        this.publications = publications;
    }

    @PostMapping("/api/trips")
    @ResponseStatus(HttpStatus.CREATED)
    public TripResponse create(@Valid @RequestBody TripCreateRequest request) {
        return publications.createTrip(request);
    }

    @GetMapping("/api/trips")
    public PageResponse<TripResponse> search(
            @RequestParam(required = false) String fromLocalityKey,
            @RequestParam(required = false) String toLocalityKey,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "passenger") String mode,
            @RequestParam(required = false) String minSeats,
            @RequestParam(required = false) String maxPrice,
            @RequestParam(required = false) String vehicleType,
            @RequestParam(required = false) String allowsAnimals,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return publications.searchTrips(fromLocalityKey, toLocalityKey, date, mode,
                parseMinSeats(minSeats), parseMaxPrice(maxPrice), parseVehicleType(vehicleType), parseAllowsAnimals(allowsAnimals), page, size);
    }

    @GetMapping("/api/trips/{id}")
    public TripResponse findById(@PathVariable UUID id) {
        return publications.getTrip(id);
    }

    @GetMapping("/api/my/trips")
    public PageResponse<TripResponse> mine(@RequestParam(required = false) String scope,
                                           @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return publications.myTrips(MyScope.parse(scope), page, size);
    }

    @PostMapping("/api/trips/{id}/cancel")
    public TripResponse cancel(@PathVariable UUID id) {
        return publications.finishTrip(id, false);
    }

    @PostMapping("/api/trips/{id}/complete")
    public TripResponse complete(@PathVariable UUID id) {
        return publications.finishTrip(id, true);
    }

    @PatchMapping("/api/trips/{id}/seats")
    public TripResponse seats(@PathVariable UUID id, @Valid @RequestBody SeatsUpdateRequest request) {
        return publications.changeSeats(id, request.offeredSeats().intValueExact());
    }

    private static Integer parseMinSeats(String value) {
        if (value == null) return null;
        if (!INTEGER_FILTER.matcher(value).matches()) throw invalidFilter();
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 1) throw invalidFilter();
            return parsed;
        } catch (NumberFormatException exception) {
            throw invalidFilter();
        }
    }

    private static BigDecimal parseMaxPrice(String value) {
        if (value == null) return null;
        if (!MONEY_FILTER.matcher(value).matches()) throw invalidFilter();
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw invalidFilter();
        }
    }

    private static VehicleType parseVehicleType(String value) {
        if (value == null) return null;
        try {
            return VehicleType.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw invalidFilter();
        }
    }

    private static Boolean parseAllowsAnimals(String value) {
        if (value == null) return null;
        if ("true".equals(value)) return true;
        if ("false".equals(value)) return false;
        throw invalidFilter();
    }

    private static ApiException invalidFilter() {
        return new ApiException(HttpStatus.BAD_REQUEST, "invalid_request", Map.of());
    }
}


