package kg.attractor.sapargo;

import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.PassengerRequest;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.PassengerRequestRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
class PassengerRequestJpaIntegrationTest {

    @Autowired
    private PassengerRequestRepository passengerRequestRepository;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Test
    @Transactional
    void shouldNotAllowTwoActiveRequestsForSamePassengerAndTrip() {
        Role role = roleRepository.findByRoleName(RoleName.CLIENT)
                .orElseThrow();

        User driver = createUser(
                "Passenger Test Driver",
                "passenger-driver-" + UUID.randomUUID() + "@example.com",
                role
        );

        User passenger = createUser(
                "Passenger Test User",
                "passenger-user-" + UUID.randomUUID() + "@example.com",
                role
        );

        driver = userRepository.saveAndFlush(driver);
        passenger = userRepository.saveAndFlush(passenger);

        Vehicle vehicle = createVehicle(driver);
        vehicle = vehicleRepository.saveAndFlush(vehicle);

        Trip trip = createTrip(driver, vehicle);
        trip = tripRepository.saveAndFlush(trip);

        PassengerRequest firstRequest = new PassengerRequest();
        firstRequest.setTrip(trip);
        firstRequest.setPassenger(passenger);
        firstRequest.setStatus(PassengerRequestStatus.PENDING);

        passengerRequestRepository.saveAndFlush(firstRequest);

        PassengerRequest secondRequest = new PassengerRequest();
        secondRequest.setTrip(trip);
        secondRequest.setPassenger(passenger);
        secondRequest.setStatus(PassengerRequestStatus.PENDING);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> passengerRequestRepository.saveAndFlush(secondRequest)
        );
    }

    @Test
    @Transactional
    void shouldAllowNewRequestAfterCancellation() {
        Role role = roleRepository.findByRoleName(RoleName.CLIENT)
                .orElseThrow();

        User driver = createUser(
                "Cancelled Test Driver",
                "cancelled-driver-" + UUID.randomUUID() + "@example.com",
                role
        );

        User passenger = createUser(
                "Cancelled Test Passenger",
                "cancelled-passenger-" + UUID.randomUUID() + "@example.com",
                role
        );

        driver = userRepository.saveAndFlush(driver);
        passenger = userRepository.saveAndFlush(passenger);

        Vehicle vehicle = createVehicle(driver);
        vehicle = vehicleRepository.saveAndFlush(vehicle);

        Trip trip = createTrip(driver, vehicle);
        trip = tripRepository.saveAndFlush(trip);

        PassengerRequest cancelledRequest = new PassengerRequest();
        cancelledRequest.setTrip(trip);
        cancelledRequest.setPassenger(passenger);
        cancelledRequest.setStatus(PassengerRequestStatus.CANCELLED);

        passengerRequestRepository.saveAndFlush(cancelledRequest);

        PassengerRequest newRequest = new PassengerRequest();
        newRequest.setTrip(trip);
        newRequest.setPassenger(passenger);
        newRequest.setStatus(PassengerRequestStatus.PENDING);

        assertDoesNotThrow(
                () -> passengerRequestRepository.saveAndFlush(newRequest)
        );
    }

    private User createUser(String name, String email, Role role) {
        User user = new User();

        user.setName(name);
        user.setEmail(email);
        user.setPassword("test-password");
        user.setLanguage(Language.RU);
        user.addRole(role);

        return user;
    }

    private Vehicle createVehicle(User owner) {
        Vehicle vehicle = new Vehicle();

        vehicle.setOwner(owner);
        vehicle.setType(VehicleType.CAR);
        vehicle.setBrand("Test");
        vehicle.setModel("Car");
        vehicle.setLicensePlate(
                "PASS-" + UUID.randomUUID().toString().substring(0, 8)
        );
        vehicle.setColor("White");
        vehicle.setPassengerCapacity(4);

        return vehicle;
    }

    private Trip createTrip(User driver, Vehicle vehicle) {
        Location from = new Location();
        from.setLabel("Bishkek");
        from.setLatitude(BigDecimal.valueOf(42.8746));
        from.setLongitude(BigDecimal.valueOf(74.5698));
        from.setLocalityKey("bishkek");
        from.setLocalityName("Bishkek");

        Location to = new Location();
        to.setLabel("Osh");
        to.setLatitude(BigDecimal.valueOf(40.5139));
        to.setLongitude(BigDecimal.valueOf(72.8161));
        to.setLocalityKey("osh");
        to.setLocalityName("Osh");

        Trip trip = new Trip();
        trip.setDriver(driver);
        trip.setVehicle(vehicle);
        trip.setFrom(from);
        trip.setTo(to);
        trip.setDepartureAt(OffsetDateTime.now().plusDays(1));
        trip.setOfferedSeats(3);
        trip.setAllowsParcels(true);
        trip.setAllowsBaggage(true);
        trip.setPricePerPassenger(BigDecimal.valueOf(500));
        trip.setStatus(TripStatus.PUBLISHED);

        return trip;
    }
}