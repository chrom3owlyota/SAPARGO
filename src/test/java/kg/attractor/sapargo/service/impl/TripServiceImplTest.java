package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.TripCreateRequest;
import kg.attractor.sapargo.dto.TripSearchRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.PassengerRequestStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.repository.PassengerRequestRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.service.UserService;
import kg.attractor.sapargo.service.VehicleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TripServiceImplTest {

    @Mock
    private PassengerRequestRepository passengerRequestRepository;

    @Mock
    private TripRepository tripRepository;

    @Mock
    private UserService userService;

    @Mock
    private VehicleService vehicleService;

    private TripServiceImpl tripService;

    private User driver;
    private Vehicle vehicle;
    private TripCreateRequest request;

    @BeforeEach
    void setUp() {
        tripService = new TripServiceImpl(
                tripRepository,
                userService,
                vehicleService,
                passengerRequestRepository
        );

        Role driverRole = new Role();
        driverRole.setId(UUID.randomUUID());
        driverRole.setRoleName(RoleName.DRIVER);

        driver = new User();
        driver.setId(UUID.randomUUID());
        driver.setPhone("+996700111222");
        driver.addRole(driverRole);

        vehicle = new Vehicle();
        vehicle.setId(UUID.randomUUID());
        vehicle.setOwner(driver);
        vehicle.setPassengerCapacity(4);

        request = new TripCreateRequest(
                vehicle.getId(),
                new LocationRequest(
                        "Бишкек", new BigDecimal("42.87"),
                        new BigDecimal("74.59"), "bishkek", "Бишкек"
                ),
                new LocationRequest(
                        "Нарын", new BigDecimal("41.43"),
                        new BigDecimal("76.00"), "naryn", "Нарын"
                ),
                OffsetDateTime.now(java.time.ZoneOffset.ofHours(6)).plusDays(2),
                3,
                true,
                true,
                "Тестовая поездка",
                new BigDecimal("500")
        );
    }

    @Test
    void shouldCreateTripForDriverWithOwnVehicle() {
        when(userService.getCurrentUser()).thenReturn(driver);
        when(vehicleService.findByOwnerId(driver.getId())).thenReturn(vehicle);
        when(tripRepository.save(any(Trip.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Trip result = tripService.create(request);

        assertNotNull(result);
        assertEquals(driver, result.getDriver());
        assertEquals(vehicle, result.getVehicle());
        assertEquals(3, result.getOfferedSeats());
        assertEquals("Бишкек", result.getFrom().getLabel());
        assertEquals("Нарын", result.getTo().getLabel());
        assertTrue(result.isAllowsParcels());

        ArgumentCaptor<Trip> captor = ArgumentCaptor.forClass(Trip.class);
        verify(tripRepository).save(captor.capture());
        assertEquals(driver, captor.getValue().getDriver());
    }

    @Test
    void shouldRejectUserWithoutDriverRole() {
        driver.getRoleAssignments().clear();
        when(userService.getCurrentUser()).thenReturn(driver);

        ApiException exception = assertThrows(
                ApiException.class,
                () -> tripService.create(request)
        );

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatus());
        verify(tripRepository, never()).save(any(Trip.class));
    }

    @Test
    void shouldRejectSeatsAboveVehicleCapacity() {
        when(userService.getCurrentUser()).thenReturn(driver);
        when(vehicleService.findByOwnerId(driver.getId())).thenReturn(vehicle);

        TripCreateRequest invalidRequest = new TripCreateRequest(
                request.vehicleId(),
                request.from(),
                request.to(),
                request.departureAt(),
                5,
                request.allowsParcels(),
                request.allowsBaggage(),
                request.comment(),
                request.pricePerPassenger()
        );

        ApiException exception = assertThrows(
                ApiException.class,
                () -> tripService.create(invalidRequest)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        verify(tripRepository, never()).save(any(Trip.class));
    }

    @Test
    void searchShouldReturnTripsWithAvailableSeats() {
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setDepartureAt(OffsetDateTime.now(java.time.ZoneOffset.ofHours(6)).plusDays(2));
        trip.setOfferedSeats(3);
        trip.setAllowsParcels(true);

        TripSearchRequest searchRequest = new TripSearchRequest(
                "bishkek", "naryn", LocalDate.now().plusDays(2), false
        );

        when(tripRepository.searchByRouteAndDate(
                eq(TripStatus.PUBLISHED),
                any(OffsetDateTime.class),
                any(OffsetDateTime.class),
                eq("bishkek"),
                eq("naryn")
        )).thenReturn(List.of(trip));

        when(passengerRequestRepository.countByTrip_IdAndStatus(
                trip.getId(), PassengerRequestStatus.CONFIRMED
        )).thenReturn(2L);

        List<Trip> result = tripService.search(searchRequest);

        assertEquals(1, result.size());
        assertEquals(trip.getId(), result.get(0).getId());
    }

    @Test
    void searchShouldExcludeTripsWithoutAvailableSeatsForPassengers() {
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setDepartureAt(OffsetDateTime.now(java.time.ZoneOffset.ofHours(6)).plusDays(2));
        trip.setOfferedSeats(2);

        TripSearchRequest searchRequest = new TripSearchRequest(
                "bishkek", "naryn", LocalDate.now().plusDays(2), false
        );

        when(tripRepository.searchByRouteAndDate(
                eq(TripStatus.PUBLISHED),
                any(OffsetDateTime.class),
                any(OffsetDateTime.class),
                eq("bishkek"),
                eq("naryn")
        )).thenReturn(List.of(trip));

        when(passengerRequestRepository.countByTrip_IdAndStatus(
                trip.getId(), PassengerRequestStatus.CONFIRMED
        )).thenReturn(2L);

        List<Trip> result = tripService.search(searchRequest);

        assertTrue(result.isEmpty());
    }

    @Test
    void searchShouldReturnTripsAllowingParcelsEvenWithoutFreeSeats() {
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setDepartureAt(OffsetDateTime.now(java.time.ZoneOffset.ofHours(6)).plusDays(2));
        trip.setOfferedSeats(0);
        trip.setAllowsParcels(true);

        TripSearchRequest searchRequest = new TripSearchRequest(
                "bishkek", "naryn", LocalDate.now().plusDays(2), true
        );

        when(tripRepository.searchByRouteAndDate(
                eq(TripStatus.PUBLISHED),
                any(OffsetDateTime.class),
                any(OffsetDateTime.class),
                eq("bishkek"),
                eq("naryn")
        )).thenReturn(List.of(trip));

        List<Trip> result = tripService.search(searchRequest);

        assertEquals(1, result.size());
        assertEquals(trip.getId(), result.get(0).getId());
    }

    @Test
    void searchShouldExcludeTripsInThePast() {
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setDepartureAt(OffsetDateTime.now(java.time.ZoneOffset.ofHours(6)).minusDays(1));
        trip.setOfferedSeats(3);

        TripSearchRequest searchRequest = new TripSearchRequest(
                "bishkek",
                "naryn",
                LocalDate.now().minusDays(1),
                false
        );

        when(tripRepository.searchByRouteAndDate(
                eq(TripStatus.PUBLISHED),
                any(OffsetDateTime.class),
                any(OffsetDateTime.class),
                eq("bishkek"),
                eq("naryn")
        )).thenReturn(List.of(trip));

        List<Trip> result = tripService.search(searchRequest);

        assertTrue(result.isEmpty());
    }

}