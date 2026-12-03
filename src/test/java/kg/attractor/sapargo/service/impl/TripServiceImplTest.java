package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.TripCreateRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.service.CatalogService;
import kg.attractor.sapargo.service.RestrictionService;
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
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TripServiceImplTest {

    @Mock
    private TripRepository tripRepository;

    @Mock
    private UserService userService;

    @Mock
    private VehicleService vehicleService;

    @Mock
    private RestrictionService restrictionService;

    private TripServiceImpl tripService;
    private final CatalogService catalogService = mock(CatalogService.class);

    private User driver;
    private Vehicle vehicle;
    private TripCreateRequest request;

    @BeforeEach
    void setUp() {
        tripService = new TripServiceImpl(
                tripRepository,
                userService,
                vehicleService,
                restrictionService,
                catalogService
        );

        lenient().when(catalogService.cargoVehicle(any()))
                .thenAnswer(call -> java.util.Arrays.asList("PORTER", "GAZELLE", "TRUCK").contains(call.<String>getArgument(0)));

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
        when(vehicleService.findUsableByOwnerIdForUpdate(driver.getId())).thenReturn(vehicle);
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
        when(vehicleService.findUsableByOwnerIdForUpdate(driver.getId())).thenReturn(vehicle);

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
    void shouldSavePickupAreaAndSmallCargo() {
        when(userService.getCurrentUser()).thenReturn(driver);
        when(vehicleService.findUsableByOwnerIdForUpdate(driver.getId())).thenReturn(vehicle);
        when(tripRepository.save(any(Trip.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trip result = tripService.create(withExtras(true, "  Асанбай, 7 микрорайон  ", true, true));

        assertTrue(result.isAllowsPickupAtAddress());
        assertEquals("Асанбай, 7 микрорайон", result.getPickupArea());
        assertTrue(result.isAllowsSmallCargo());
    }

    @Test
    void shouldDropPickupAreaWithoutPickupFlag() {
        when(userService.getCurrentUser()).thenReturn(driver);
        when(vehicleService.findUsableByOwnerIdForUpdate(driver.getId())).thenReturn(vehicle);
        when(tripRepository.save(any(Trip.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trip result = tripService.create(withExtras(false, "Асанбай", false, true));

        assertFalse(result.isAllowsPickupAtAddress());
        assertNull(result.getPickupArea());
        assertFalse(result.isAllowsSmallCargo());
    }

    @Test
    void shouldRejectSmallCargoWithoutParcels() {
        when(userService.getCurrentUser()).thenReturn(driver);
        when(vehicleService.findUsableByOwnerIdForUpdate(driver.getId())).thenReturn(vehicle);

        ApiException exception = assertThrows(ApiException.class,
                () -> tripService.create(withExtras(false, null, true, false)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        assertEquals("requires_parcels", exception.getFieldErrors().get("allowsSmallCargo"));
        verify(tripRepository, never()).save(any(Trip.class));
    }

    @Test
    void shouldReturnFieldErrorForSeatsAboveCapacity() {
        when(userService.getCurrentUser()).thenReturn(driver);
        when(vehicleService.findUsableByOwnerIdForUpdate(driver.getId())).thenReturn(vehicle);

        ApiException exception = assertThrows(ApiException.class, () -> tripService.create(seats(5, true)));

        assertEquals("out_of_range", exception.getFieldErrors().get("offeredSeats"));
    }

    @Test
    void shouldRequireCapabilityWithoutSeats() {
        when(userService.getCurrentUser()).thenReturn(driver);
        when(vehicleService.findUsableByOwnerIdForUpdate(driver.getId())).thenReturn(vehicle);

        ApiException exception = assertThrows(ApiException.class, () -> tripService.create(seats(0, false)));

        assertEquals("trip_needs_capability", exception.getFieldErrors().get("offeredSeats"));
        verify(tripRepository, never()).save(any(Trip.class));
    }

    @Test
    void shouldAllowOnePassengerInCargoVehicle() {
        vehicle.setType("GAZELLE");
        vehicle.setPassengerCapacity(2);
        when(userService.getCurrentUser()).thenReturn(driver);
        when(vehicleService.findUsableByOwnerIdForUpdate(driver.getId())).thenReturn(vehicle);
        when(tripRepository.save(any(Trip.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trip result = tripService.create(seats(1, false));

        assertEquals(1, result.getOfferedSeats());
        assertEquals(new BigDecimal("500.00"), result.getPricePerPassenger());
    }

    @Test
    void shouldAllowCargoVehicleWithoutPassenger() {
        vehicle.setType("TRUCK");
        when(userService.getCurrentUser()).thenReturn(driver);
        when(vehicleService.findUsableByOwnerIdForUpdate(driver.getId())).thenReturn(vehicle);
        when(tripRepository.save(any(Trip.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Trip result = tripService.create(seats(0, true));

        assertEquals(0, result.getOfferedSeats());
        assertNull(result.getPricePerPassenger());
    }

    @Test
    void shouldRejectSeveralPassengersInCargoVehicle() {
        vehicle.setType("PORTER");
        vehicle.setPassengerCapacity(3);
        when(userService.getCurrentUser()).thenReturn(driver);
        when(vehicleService.findUsableByOwnerIdForUpdate(driver.getId())).thenReturn(vehicle);

        ApiException exception = assertThrows(ApiException.class, () -> tripService.create(seats(2, true)));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
        assertEquals("cargo_one_passenger", exception.getFieldErrors().get("offeredSeats"));
        verify(tripRepository, never()).save(any(Trip.class));
    }

    @Test
    void shouldRejectPassengerWhenCargoVehicleHasNoSeats() {
        vehicle.setType("PORTER");
        vehicle.setPassengerCapacity(0);
        when(userService.getCurrentUser()).thenReturn(driver);
        when(vehicleService.findUsableByOwnerIdForUpdate(driver.getId())).thenReturn(vehicle);

        ApiException exception = assertThrows(ApiException.class, () -> tripService.create(seats(1, true)));

        assertEquals("passenger_capacity", exception.getFieldErrors().get("offeredSeats"));
        verify(tripRepository, never()).save(any(Trip.class));
    }

    private TripCreateRequest seats(int count, boolean parcels) {
        return new TripCreateRequest(request.vehicleId(), request.from(), request.to(), request.departureAt(),
                count, parcels, request.allowsBaggage(), request.comment(), request.pricePerPassenger());
    }

    private TripCreateRequest withExtras(boolean pickup, String area, boolean smallCargo, boolean parcels) {
        return new TripCreateRequest(request.vehicleId(), request.from(), request.to(), request.departureAt(),
                request.offeredSeats().intValueExact(), parcels, request.allowsBaggage(), request.comment(),
                request.pricePerPassenger(), pickup, area, smallCargo);
    }
}