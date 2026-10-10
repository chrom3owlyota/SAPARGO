package kg.attractor.sapargo;

import jakarta.persistence.EntityManager;
import kg.attractor.sapargo.dto.PassengerRequestResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.PassengerRequest;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.PassengerRequestRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.PassengerRequestService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class PassengerRequestCreationIntegrationTest {
    @Autowired
    private PassengerRequestService passengerRequestService;
    @Autowired
    private PassengerRequestRepository passengerRequestRepository;
    @Autowired
    private TripRepository tripRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private VehicleRepository vehicleRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private EntityManager entityManager;

    private User driver;
    private User passenger;
    private Trip trip;

    @BeforeEach
    void setUp() {
        driver = createUser("Driver");
        driver.addRole(roleRepository.findByRoleName(RoleName.DRIVER).orElseThrow());
        userRepository.saveAndFlush(driver);
        passenger = createUser("Passenger");

        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(driver);
        vehicle.setType(VehicleType.CAR);
        vehicle.setBrand("Toyota");
        vehicle.setModel("Camry");
        vehicle.setLicensePlate("TEST-" + UUID.randomUUID().toString().substring(0, 8));
        vehicle.setColor("White");
        vehicle.setPassengerCapacity(4);
        vehicleRepository.saveAndFlush(vehicle);

        trip = new Trip();
        trip.setDriver(driver);
        trip.setVehicle(vehicle);
        trip.setFrom(location("Bishkek", "kg:bishkek", "42.8746", "74.5698"));
        trip.setTo(location("Naryn", "kg:naryn", "41.4287", "75.9911"));
        trip.setDepartureAt(OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(1));
        trip.setOfferedSeats(1);
        trip.setPricePerPassenger(new BigDecimal("700.00"));
        trip.setStatus(TripStatus.PUBLISHED);
        tripRepository.saveAndFlush(trip);

        signIn(passenger);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createsPendingRequestWithoutReservingSeat() {
        PassengerRequestResponse response = passengerRequestService.create(trip.getId());
        entityManager.clear();

        PassengerRequest saved = passengerRequestRepository.findById(response.id()).orElseThrow();
        assertEquals(trip.getId(), response.tripId());
        assertEquals(passenger.getId(), response.passenger().id());
        assertEquals(PassengerRequestStatus.PENDING, response.status());
        assertNull(response.agreedPrice());
        assertEquals(ZoneOffset.ofHours(6), response.createdAt().getOffset());
        assertEquals(ZoneOffset.ofHours(6), response.updatedAt().getOffset());
        assertEquals(passenger.getId(), saved.getPassenger().getId());
        assertEquals(PassengerRequestStatus.PENDING, saved.getStatus());
        assertNull(saved.getAgreedPrice());
        assertEquals(1, tripRepository.findById(trip.getId()).orElseThrow().getOfferedSeats());
        assertEquals(0, passengerRequestRepository.countByTrip_IdAndStatus(
                trip.getId(), PassengerRequestStatus.CONFIRMED));
    }

    @Test
    void rejectsDuplicatePendingRequest() {
        saveRequest(passenger, PassengerRequestStatus.PENDING);
        assertError(HttpStatus.CONFLICT, "duplicate_request");
    }

    @Test
    void rejectsDuplicateConfirmedRequest() {
        saveRequest(passenger, PassengerRequestStatus.CONFIRMED);
        assertError(HttpStatus.CONFLICT, "duplicate_request");
    }

    @Test
    void allowsNewRequestAfterCancellation() {
        PassengerRequest previous = saveRequest(passenger, PassengerRequestStatus.CANCELLED);
        PassengerRequestResponse response = passengerRequestService.create(trip.getId());

        assertNotEquals(previous.getId(), response.id());
        assertEquals(PassengerRequestStatus.PENDING, response.status());
        assertEquals(PassengerRequestStatus.CANCELLED, previous.getStatus());
    }

    @Test
    void pendingRequestsDoNotPreventAnotherPassengerFromApplying() {
        saveRequest(createUser("Other passenger"), PassengerRequestStatus.PENDING);

        PassengerRequestResponse response = passengerRequestService.create(trip.getId());

        assertEquals(PassengerRequestStatus.PENDING, response.status());
        assertEquals(2, passengerRequestRepository.countByTrip_IdAndStatus(
                trip.getId(), PassengerRequestStatus.PENDING));
    }

    @Test
    void rejectsRequestForOwnTrip() {
        signIn(driver);
        assertError(HttpStatus.FORBIDDEN, "self_request");
    }

    @Test
    void requiresPhone() {
        passenger.setPhone(null);
        userRepository.saveAndFlush(passenger);
        assertError(HttpStatus.CONFLICT, "phone_required");
    }

    @Test
    void rejectsRequestWhenAllSeatsAreConfirmed() {
        saveRequest(createUser("Confirmed passenger"), PassengerRequestStatus.CONFIRMED);
        assertError(HttpStatus.CONFLICT, "no_seats");
    }

    @Test
    void rejectsCancelledTrip() {
        trip.setStatus(TripStatus.CANCELLED);
        tripRepository.saveAndFlush(trip);
        assertError(HttpStatus.CONFLICT, "publication_closed");
    }

    @Test
    void rejectsDepartedTrip() {
        trip.setDepartureAt(OffsetDateTime.now().minusMinutes(1));
        tripRepository.saveAndFlush(trip);
        assertError(HttpStatus.CONFLICT, "publication_closed");
    }

    @Test
    void rejectsMissingTrip() {
        ApiException exception = assertThrows(ApiException.class,
                () -> passengerRequestService.create(UUID.randomUUID()));
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
        assertEquals("not_found", exception.getCode());
    }

    @Test
    void requiresAuthentication() {
        SecurityContextHolder.clearContext();
        assertError(HttpStatus.UNAUTHORIZED, "authentication_required");
    }

    private void assertError(HttpStatus status, String code) {
        ApiException exception = assertThrows(ApiException.class,
                () -> passengerRequestService.create(trip.getId()));
        assertEquals(status, exception.getStatus());
        assertEquals(code, exception.getCode());
    }

    private User createUser(String name) {
        User user = new User();
        user.setName(name);
        user.setEmail(UUID.randomUUID() + "@example.com");
        user.setPassword("test-password");
        user.setPhone("+996700123456");
        user.addRole(roleRepository.findByRoleName(RoleName.CLIENT).orElseThrow());
        return userRepository.saveAndFlush(user);
    }

    private PassengerRequest saveRequest(User user, PassengerRequestStatus status) {
        PassengerRequest request = new PassengerRequest();
        request.setTrip(trip);
        request.setPassenger(user);
        request.setStatus(status);
        if (status == PassengerRequestStatus.CONFIRMED) {
            request.setAgreedPrice(new BigDecimal("700.00"));
        }
        return passengerRequestRepository.saveAndFlush(request);
    }

    private Location location(String name, String key, String latitude, String longitude) {
        Location location = new Location();
        location.setLabel(name);
        location.setLocalityKey(key);
        location.setLocalityName(name);
        location.setLatitude(new BigDecimal(latitude));
        location.setLongitude(new BigDecimal(longitude));
        return location;
    }

    private void signIn(User user) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                user.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_CLIENT"))));
        SecurityContextHolder.setContext(context);
    }
}
