package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.VehicleSnapshot;
import kg.attractor.sapargo.models.enums.VehicleType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.*;

class TripSeatsTest {

    @ParameterizedTest
    @EnumSource(value = VehicleType.class, names = {"PORTER", "GAZELLE", "TRUCK"})
    void cargoVehicleTakesAtMostOnePassenger(VehicleType type) {
        VehicleSnapshot vehicle = vehicle(type, 3);

        assertNull(TripSeats.error(vehicle, 0, true));
        assertNull(TripSeats.error(vehicle, 1, false));
        assertEquals("cargo_one_passenger", TripSeats.error(vehicle, 2, true));
    }

    @ParameterizedTest
    @EnumSource(value = VehicleType.class, names = {"CAR", "MINIVAN"})
    void passengerVehicleUsesItsCapacity(VehicleType type) {
        VehicleSnapshot vehicle = vehicle(type, 4);

        assertNull(TripSeats.error(vehicle, 4, false));
        assertEquals("out_of_range", TripSeats.error(vehicle, 5, false));
    }

    @Test
    void cargoVehicleWithoutSeatsCannotTakePassenger() {
        assertEquals("passenger_capacity", TripSeats.error(vehicle(VehicleType.TRUCK, 0), 1, true));
    }

    @Test
    void tripNeedsSeatsOrParcels() {
        assertEquals("trip_needs_capability", TripSeats.error(vehicle(VehicleType.PORTER, 1), 0, false));
        assertEquals("out_of_range", TripSeats.error(vehicle(VehicleType.CAR, 4), -1, true));
    }

    @Test
    void validateThrowsFieldError() {
        ApiException exception = assertThrows(ApiException.class,
                () -> TripSeats.validate(vehicle(VehicleType.GAZELLE, 2), 2, true));

        assertEquals("validation_failed", exception.getCode());
        assertEquals("cargo_one_passenger", exception.getFieldErrors().get("offeredSeats"));
    }

    private VehicleSnapshot vehicle(VehicleType type, int capacity) {
        Vehicle vehicle = new Vehicle();
        vehicle.setType(type);
        vehicle.setPassengerCapacity(capacity);
        return VehicleSnapshot.from(vehicle);
    }
}