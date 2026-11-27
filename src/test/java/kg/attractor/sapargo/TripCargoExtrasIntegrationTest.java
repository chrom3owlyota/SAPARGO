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
import kg.attractor.sapargo.models.enums.CargoSort;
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
    void separateCargoDimensionsAreSavedAndReturnedWithReadableText() {
        User client = user(false);
        CargoRequestResponse created = as(client, () -> publications.createCargo(sized(new BigDecimal("2000"),
                future(), new BigDecimal("2.5"), new BigDecimal("1.2"), new BigDecimal("0.8"))));

        CargoRequestResponse loaded = publications.getCargo(created.id());

        assertEquals(0, new BigDecimal("2.50").compareTo(loaded.lengthM()));
        assertEquals(0, new BigDecimal("1.20").compareTo(loaded.widthM()));
        assertEquals(0, new BigDecimal("0.80").compareTo(loaded.heightM()));
        assertEquals("2.5 × 1.2 × 0.8 м", loaded.dimensions());
    }

    @Test
    void oldTextDimensionsStayReadable() {
        User client = user(false);
        CargoRequestResponse created = as(client, () -> publications.createCargo(cargo(0)));

        CargoRequestResponse loaded = publications.getCargo(created.id());

        assertEquals("Диван 200 x 90 x 80 см", loaded.dimensions());
        assertNull(loaded.lengthM());
        assertNull(loaded.widthM());
        assertNull(loaded.heightM());
    }

    @Test
    void cargoSortingIsPredictableAndWorksWithFiltersAndPages() {
        User client = user(false);
        OffsetDateTime base = future();
        CargoRequestResponse cheap = as(client, () -> publications.createCargo(
                sized(new BigDecimal("1000"), base.plusHours(3), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE)));
        CargoRequestResponse middle = as(client, () -> publications.createCargo(
                sized(new BigDecimal("2000"), base.plusHours(1), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE)));
        CargoRequestResponse expensive = as(client, () -> publications.createCargo(
                sized(new BigDecimal("3000"), base.plusHours(2), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE)));
        jdbc.update("update cargo_requests set created_at = now() - interval '3 hours' where id = ?", middle.id());
        jdbc.update("update cargo_requests set created_at = now() - interval '2 hours' where id = ?", expensive.id());
        jdbc.update("update cargo_requests set created_at = now() - interval '1 hours' where id = ?", cheap.id());

        assertEquals(List.of(middle.id(), expensive.id(), cheap.id()), ids(null));
        assertEquals(List.of(middle.id(), expensive.id(), cheap.id()), ids(CargoSort.DEPARTURE));
        assertEquals(List.of(cheap.id(), expensive.id(), middle.id()), ids(CargoSort.PUBLISHED));
        assertEquals(List.of(cheap.id(), middle.id(), expensive.id()), ids(CargoSort.PRICE_ASC));
        assertEquals(List.of(expensive.id(), middle.id(), cheap.id()), ids(CargoSort.PRICE_DESC));
        var second = publications.searchCargo(routeKey, routeKey, null, VehicleType.PORTER, CargoSort.PRICE_ASC, 1, 1);
        assertEquals(3, second.totalElements());
        assertEquals(middle.id(), second.items().get(0).id());
        assertEquals(0, publications.searchCargo(routeKey, routeKey, null, VehicleType.TRUCK, CargoSort.PRICE_ASC, 0, 20)
                .totalElements());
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

    private List<UUID> ids(CargoSort sort) {
        return publications.searchCargo(routeKey, routeKey, null, VehicleType.PORTER, sort, 0, 20).items().stream()
                .map(CargoRequestResponse::id).toList();
    }

    private CargoRequestCreateRequest sized(BigDecimal budget, OffsetDateTime departure, BigDecimal length,
                                            BigDecimal width, BigDecimal height) {
        return new CargoRequestCreateRequest(location("A"), location("B"), departure, "Мебель",
                VehicleType.PORTER, new BigDecimal("150.000"), null, budget, null, 1, null, null,
                length, width, height);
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
