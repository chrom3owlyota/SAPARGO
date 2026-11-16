package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.VehicleSnapshot;
import org.springframework.http.HttpStatus;

import java.util.Map;

final class TripSeats {
    static final int CARGO_PASSENGER_LIMIT = 1;

    private TripSeats() {
    }

    static boolean cargo(VehicleSnapshot vehicle) {
        return vehicle.getType() != null && vehicle.getType().isCargo();
    }

    static String error(VehicleSnapshot vehicle, int seats, boolean allowsParcels) {
        if (seats < 0) return "out_of_range";
        boolean cargo = cargo(vehicle);
        if (cargo && seats > CARGO_PASSENGER_LIMIT) return "cargo_one_passenger";
        if (seats > vehicle.getPassengerCapacity()) return cargo ? "passenger_capacity" : "out_of_range";
        if (seats == 0 && !allowsParcels) return "trip_needs_capability";
        return null;
    }

    static void validate(VehicleSnapshot vehicle, int seats, boolean allowsParcels) {
        String error = error(vehicle, seats, allowsParcels);
        if (error != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("offeredSeats", error));
        }
    }
}