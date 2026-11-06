package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.PopularDirectionCount;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PopularDirectionsIntegrationTest {
    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");

    private final String prefix = "popular-test:" + UUID.randomUUID();

    @Autowired private MockMvc mvc;
    @Autowired private TripRepository trips;
    @Autowired private CargoRequestRepository cargoRequests;
    @Autowired private PopularDirectionsRepository directions;
    @Autowired private RideRequestRepository rides;
    @Autowired private PassengerRequestRepository passengers;
    @Autowired private RoleRepository roles;
    @Autowired private UserRepository users;
    @Autowired private VehicleRepository vehicles;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void countsMatchSearchForEachRoleAndIgnoreUnavailablePublications() throws Exception {
        Role driverRole = roles.findByRoleName(RoleName.DRIVER).orElseThrow();
        Role clientRole = roles.findByRoleName(RoleName.CLIENT).orElseThrow();
        String fromA = prefix + ":bishkek";
        String toA = prefix + ":naryn";
        String fromB = prefix + ":osh-from";
        String toB = prefix + ":osh";

        createTrip(fromA, "Бишкек", toA, "Нарын", TripStatus.PUBLISHED, driverRole);
        createTrip(fromA, "Бишкек", toA, "Нарын", TripStatus.PUBLISHED, driverRole);
        createTrip(fromA, "Бишкек", toA, "Нарын", TripStatus.PUBLISHED, driverRole);
        CargoRequest cargo = createCargo(fromA, "Бишкек", toA, "Нарын", CargoRequestStatus.OPEN, clientRole);
        createTrip(fromB, "Ош", toB, "Узген", TripStatus.PUBLISHED, driverRole);
        createCargo(fromB, "Ош", toB, "Узген", CargoRequestStatus.OPEN, clientRole);

        createTrip(fromA, "Бишкек", toA, "Нарын", TripStatus.CANCELLED, driverRole);
        createTrip(null, "Бишкек", toA, "Нарын", TripStatus.PUBLISHED, driverRole);
        Trip oldPublication = createTrip(fromA, "Бишкек", toA, "Нарын", TripStatus.PUBLISHED, driverRole);
        jdbc.update("update trips set created_at = now() - interval '31 days' where id = ?", oldPublication.getId());
        createCargo(fromA, "Бишкек", toA, "Нарын", CargoRequestStatus.CANCELLED, clientRole);
        createCargo(fromA, "Бишкек", toA, "Нарын", CargoRequestStatus.DRIVER_SELECTED, clientRole);
        Trip past = createTrip(fromA, "Бишкек", toA, "Нарын", TripStatus.PUBLISHED, driverRole);
        past.setDepartureAt(OffsetDateTime.now().minusHours(1));
        Trip removed = createTrip(fromA, "Бишкек", toA, "Нарын", TripStatus.PUBLISHED, driverRole);
        removed.setRemovedAt(OffsetDateTime.now());
        removed.setRemovalReason("Проверка скрытой публикации");
        Trip full = createTrip(fromA, "Бишкек", toA, "Нарын", TripStatus.PUBLISHED, driverRole);
        full.setOfferedSeats(1);
        PassengerRequest passenger = new PassengerRequest();
        passenger.setTrip(full);
        passenger.setPassenger(cargo.getClient());
        passenger.setStatus(PassengerRequestStatus.CONFIRMED);
        passengers.saveAndFlush(passenger);
        trips.flush();
        cargoRequests.flush();

        RideRequest ride = new RideRequest();
        ride.setPassenger(cargo.getClient());
        ride.setFrom(location("Бишкек", fromA));
        ride.setTo(location("Нарын", toA));
        ride.setDepartureAt(OffsetDateTime.now().plusDays(2));
        ride.setPassengers(1);
        ride.setContactMethod(ContactMethod.CALL);
        rides.saveAndFlush(ride);

        OffsetDateTime now = OffsetDateTime.now();
        List<PopularDirectionCount> tripRows = directions.find("client", now, 1000);
        List<PopularDirectionCount> rideRows = directions.find("driver", now, 1000);
        assertEquals(4L, countFor(tripRows, fromA, toA));
        assertEquals(1L, countFor(tripRows, fromB, toB));
        assertFalse(tripRows.stream().anyMatch(row -> row.fromLocalityKey() == null));
        assertEquals(1L, countFor(rideRows, fromA, toA));
        assertEquals(0L, countFor(rideRows, fromB, toB));
        var page = org.springframework.data.domain.PageRequest.of(0, 20);
        assertEquals(countFor(tripRows, fromA, toA), trips.search(TripStatus.PUBLISHED, now,
                fromA, toA, false, now, now.plusDays(1), false, PassengerRequestStatus.CONFIRMED,
                null, null, null, page).getTotalElements());
        assertEquals(countFor(rideRows, fromA, toA), rides.search(RideRequestStatus.OPEN, now,
                fromA, toA, false, now, now.plusDays(1), page).getTotalElements());

        ride.setStatus(RideRequestStatus.CANCELLED);
        rides.flush();
        assertEquals(0L, countFor(directions.find("driver", now, 1000), fromA, toA));
        mvc.perform(get("/api/directions/popular"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray());
        mvc.perform(get("/api/directions/popular").param("role", "driver"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray());
        mvc.perform(get("/api/directions/popular").param("role", "admin"))
                .andExpect(status().isBadRequest());
    }

    private static long countFor(List<PopularDirectionCount> rows, String fromKey, String toKey) {
        return rows.stream()
                .filter(row -> fromKey.equals(row.fromLocalityKey()) && toKey.equals(row.toLocalityKey()))
                .map(PopularDirectionCount::publicationCount)
                .findFirst()
                .orElse(0L);
    }

    private Trip createTrip(String fromKey, String fromName, String toKey, String toName,
                            TripStatus status, Role driverRole) {
        User driver = new User();
        driver.setName("Popular test driver");
        driver.setEmail("popular-driver-" + UUID.randomUUID() + "@example.com");
        driver.setPassword("test-password");
        driver.setLanguage(Language.RU);
        driver.addRole(driverRole);
        driver = users.saveAndFlush(driver);

        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(driver);
        vehicle.setType(VehicleType.CAR);
        vehicle.setBrand("Test");
        vehicle.setModel("Popular route");
        vehicle.setLicensePlate("POP-" + UUID.randomUUID().toString().substring(0, 8));
        vehicle.setColor("White");
        vehicle.setPassengerCapacity(4);
        vehicle = vehicles.saveAndFlush(vehicle);

        Trip trip = new Trip();
        trip.setDriver(driver);
        trip.setVehicle(vehicle);
        trip.setFrom(location(fromName, fromKey));
        trip.setTo(location(toName, toKey));
        trip.setDepartureAt(OffsetDateTime.now(BISHKEK).plusDays(3));
        trip.setOfferedSeats(3);
        trip.setAllowsParcels(true);
        trip.setAllowsBaggage(true);
        trip.setPricePerPassenger(new BigDecimal("700.00"));
        trip.setStatus(status);
        return trips.saveAndFlush(trip);
    }

    private CargoRequest createCargo(String fromKey, String fromName, String toKey, String toName,
                                     CargoRequestStatus status, Role clientRole) {
        User client = new User();
        client.setName("Popular test client");
        client.setEmail("popular-client-" + UUID.randomUUID() + "@example.com");
        client.setPassword("test-password");
        client.setLanguage(Language.RU);
        client.addRole(clientRole);
        client = users.saveAndFlush(client);

        CargoRequest request = new CargoRequest();
        request.setClient(client);
        request.setFrom(location(fromName, fromKey));
        request.setTo(location(toName, toKey));
        request.setDepartureAt(OffsetDateTime.now(BISHKEK).plusDays(3));
        request.setCargoType("Test cargo");
        request.setVehicleType(VehicleType.PORTER);
        request.setWeightKg(new BigDecimal("100.000"));
        request.setDimensions("100x100x100");
        request.setBudget(new BigDecimal("1000.00"));
        request.setStatus(status);
        return cargoRequests.saveAndFlush(request);
    }

    private static Location location(String name, String key) {
        Location location = new Location();
        location.setLabel(name);
        location.setLocalityName(name);
        location.setLocalityKey(key);
        location.setLatitude(new BigDecimal("42.8700"));
        location.setLongitude(new BigDecimal("74.5900"));
        return location;
    }
}
