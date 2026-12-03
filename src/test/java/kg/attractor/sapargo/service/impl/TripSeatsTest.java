package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.VehicleSnapshot;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TripSeatsTest {

    @Test
    void cargoVehicleTakesAtMostOnePassenger() {
        VehicleSnapshot vehicle = vehicle("PORTER", 3);

        assertNull(TripSeats.error(vehicle, true, 0, true));
        assertNull(TripSeats.error(vehicle, true, 1, false));
        assertEquals("cargo_one_passenger", TripSeats.error(vehicle, true, 2, true));
    }

    @Test
    void passengerVehicleUsesItsCapacity() {
        VehicleSnapshot vehicle = vehicle("CAR", 4);

        assertNull(TripSeats.error(vehicle, false, 4, false));
        assertEquals("out_of_range", TripSeats.error(vehicle, false, 5, false));
    }

    @Test
    void cargoVehicleWithoutSeatsCannotTakePassenger() {
        assertEquals("passenger_capacity", TripSeats.error(vehicle("TRUCK", 0), true, 1, true));
    }

    @Test
    void tripNeedsSeatsOrParcels() {
        assertEquals("trip_needs_capability", TripSeats.error(vehicle("PORTER", 1), true, 0, false));
        assertEquals("out_of_range", TripSeats.error(vehicle("CAR", 4), false, -1, true));
    }

    @Test
    void validateThrowsFieldError() {
        ApiException exception = assertThrows(ApiException.class,
                () -> TripSeats.validate(vehicle("GAZELLE", 2), true, 2, true));

        assertEquals("validation_failed", exception.getCode());
        assertEquals("cargo_one_passenger", exception.getFieldErrors().get("offeredSeats"));
    }

    private VehicleSnapshot vehicle(String type, int capacity) {
        Vehicle vehicle = new Vehicle();
        vehicle.setType(type);
        vehicle.setPassengerCapacity(capacity);
        return VehicleSnapshot.from(vehicle);
    }
}
