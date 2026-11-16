package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.CargoRequestCreateRequest;
import kg.attractor.sapargo.dto.AnimalRequestCreateRequest;
import kg.attractor.sapargo.dto.CargoRequestResponse;
import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.TripCreateRequest;
import kg.attractor.sapargo.dto.TripResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class TripCargoExtrasIntegrationTest {
    @Autowired PublicationService publications;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();
    private final String routeKey = "test:" + UUID.randomUUID();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (UUID id : testUsers) {
            jdbc.update("delete from cargo_requests where client_id = ?", id);
            jdbc.update("delete from trips where driver_id = ?", id);
            jdbc.update("delete from vehicles where owner_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    @Test
    void tripExtrasAreSavedAndReturned() {
        User driver = user(true);
        TripResponse created = as(driver, () -> publications.createTrip(new TripCreateRequest(null,
                location("A"), location("B"), future(), BigDecimal.valueOf(2), true, false, null, new BigDecimal("700"),
                true, " Асанбай ", true, true)));

        TripResponse loaded = publications.getTrip(created.id());

        assertTrue(loaded.allowsPickupAtAddress());
        assertEquals("Асанбай", loaded.pickupArea());
        assertTrue(loaded.allowsSmallCargo());
        assertTrue(loaded.allowsAnimals());
    }

    @Test
    void tripWithoutExtrasHasDefaults() {
        User driver = user(true);
        TripResponse created = as(driver, () -> publications.createTrip(new TripCreateRequest(null,
                location("A"), location("B"), future(), 2, false, false, null, new BigDecimal("700"))));

        TripResponse loaded = publications.getTrip(created.id());

        assertFalse(loaded.allowsPickupAtAddress());
        assertNull(loaded.pickupArea());
        assertFalse(loaded.allowsSmallCargo());
        assertFalse(loaded.allowsAnimals());
    }

    @Test
    void pickupAreaIsNotSavedWithoutPickupFlag() {
        User driver = user(true);
        TripResponse created = as(driver, () -> publications.createTrip(new TripCreateRequest(null,
                location("A"), location("B"), future(), 2, false, false, null, new BigDecimal("700"),
                false, "Асанбай", false)));

        assertNull(publications.getTrip(created.id()).pickupArea());
    }

    @Test
    void smallCargoRequiresParcels() {
        User driver = user(true);
        ApiException error = assertThrows(ApiException.class, () -> as(driver, () -> publications.createTrip(
                new TripCreateRequest(null, location("A"), location("B"), future(), 2, false, false, null,
                        new BigDecimal("700"), false, null, true))));

        assertEquals("validation_failed", error.getCode());
        assertEquals("requires_parcels", error.getFieldErrors().get("allowsSmallCargo"));
    }

    @Test
    void cargoLoadersAreSavedAndDefaultToZero() {
        User client = user(false);
        CargoRequestResponse withLoaders = as(client, () -> publications.createCargo(cargo(3)));
        CargoRequestResponse withoutLoaders = as(client, () -> publications.createCargo(cargo(null)));

        assertEquals(3, publications.getCargo(withLoaders.id()).loaders());
        assertEquals(0, publications.getCargo(withoutLoaders.id()).loaders());
    }

    @Test
    void animalRequestDoesNotNeedCargoMeasurementsAndIsSeparatedFromCargoSearch() {
        User client = user(false);
        CargoRequestResponse animal = as(client, () -> publications.createAnimalRequest(
                new AnimalRequestCreateRequest(location("A"), location("B"), future(), "SHEEP",
                        new BigDecimal("12"), VehicleType.TRUCK, new BigDecimal("8000"), null)));

        CargoRequestResponse loaded = publications.getAnimalRequest(animal.id());
        var animals = publications.searchAnimals(routeKey, routeKey, null, VehicleType.TRUCK, 0, 20);
        var cargo = publications.searchCargo(routeKey, routeKey, null, VehicleType.TRUCK, 0, 20);

        assertEquals(CargoRequestKind.ANIMALS, loaded.requestType());
        assertEquals("SHEEP", loaded.animalType());
        assertEquals(12, loaded.animalCount());
        assertNull(loaded.cargoType());
        assertNull(loaded.weightKg());
        assertNull(loaded.dimensions());
        assertTrue(animals.items().stream().anyMatch(item -> item.id().equals(animal.id())));
        assertFalse(cargo.items().stream().anyMatch(item -> item.id().equals(animal.id())));
    }

    @Test
    void oldRowsGetDefaultValuesFromMigration() {
        User driver = user(true);
        TripResponse trip = as(driver, () -> publications.createTrip(new TripCreateRequest(null,
                location("A"), location("B"), future(), 2, true, false, null, new BigDecimal("700"))));
        jdbc.update("update trips set allows_pickup_at_address = default, pickup_area = default, "
                + "allows_small_cargo = default where id = ?", trip.id());

        TripResponse loaded = publications.getTrip(trip.id());

        assertFalse(loaded.allowsPickupAtAddress());
        assertNull(loaded.pickupArea());
        assertFalse(loaded.allowsSmallCargo());
    }

    private CargoRequestCreateRequest cargo(Integer loaders) {
        return new CargoRequestCreateRequest(location("A"), location("B"), future(), "Мебель",
                VehicleType.PORTER, new BigDecimal("150.000"), "Диван 200 x 90 x 80 см",
                new BigDecimal("2000"), null, loaders);
    }

    private User user(boolean driver) {
        User user = new User();
        user.setName("Extras test");
        user.setEmail("extras-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone("+996700123456");
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        if (driver) user.addRole(roles.findByRoleName(RoleName.DRIVER).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        if (driver) {
            Vehicle vehicle = new Vehicle();
            vehicle.setOwner(user);
            vehicle.setType(VehicleType.CAR);
            vehicle.setBrand("Test");
            vehicle.setModel("Car");
            vehicle.setColor("White");
            vehicle.setLicensePlate("E" + UUID.randomUUID().toString().substring(0, 8));
            vehicle.setPassengerCapacity(4);
            vehicles.saveAndFlush(vehicle);
        }
        return user;
    }

    private LocationRequest location(String label) {
        return new LocationRequest(label, new BigDecimal("42.87"), new BigDecimal("74.59"), routeKey, "Бишкек");
    }

    private static OffsetDateTime future() {
        return OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(1);
    }

    private static <T> T as(User user, Supplier<T> action) {
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user.getEmail(), null, List.of()));
        SecurityContextHolder.setContext(context);
        try {
            return action.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}