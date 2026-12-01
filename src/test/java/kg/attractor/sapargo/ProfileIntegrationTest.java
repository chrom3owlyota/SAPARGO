package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.Role;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.CargoOfferService;
import kg.attractor.sapargo.service.ParcelRequestService;
import kg.attractor.sapargo.service.PassengerRequestService;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ProfileIntegrationTest {
    @Autowired kg.attractor.sapargo.service.TransportStatisticsService statistics;
    @Autowired kg.attractor.sapargo.service.impl.MyActivityService activity;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired PublicationService publications;
    @Autowired PassengerRequestService passengers;
    @Autowired ParcelRequestService parcels;
    @Autowired CargoOfferService offers;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();
    private final String routeKey = "profile-test:" + UUID.randomUUID();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (UUID id : testUsers) {
            jdbc.update("delete from passenger_requests where passenger_id = ? or trip_id in (select id from trips where driver_id = ?)", id, id);
            jdbc.update("delete from parcel_requests where sender_id = ? or trip_id in (select id from trips where driver_id = ?)", id, id);
            jdbc.update("delete from cargo_offers where cargo_request_id in (select id from cargo_requests where client_id = ?) or vehicle_id in (select id from vehicles where owner_id = ?)", id, id);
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
    void nameUpdateRequiresSessionValidatesLengthAndIsVisibleInPublications() throws Exception {
        User driver = account(VehicleType.CAR);
        TripResponse trip = trip(driver, future());

        mvc.perform(json(patch("/api/account/name"), Map.of("name", "Новое имя")))
                .andExpect(status().isUnauthorized());
        mvc.perform(json(patch("/api/account/name"), Map.of("name", "   ")).with(user(driver.getEmail())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists());
        mvc.perform(json(patch("/api/account/name"), Map.of("name", "x".repeat(101))).with(user(driver.getEmail())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists());
        assertEquals("Profile test", users.findById(driver.getId()).orElseThrow().getName());

        mvc.perform(json(patch("/api/account/name"), Map.of("name", "  Новое имя  ")).with(user(driver.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Новое имя"))
                .andExpect(jsonPath("$.email").value(driver.getEmail()));
        assertEquals("Новое имя", users.findById(driver.getId()).orElseThrow().getName());
        mvc.perform(get("/api/trips/{id}", trip.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driver.name").value("Новое имя"));
    }

    @Test
    void publishedFutureTripBlocksVehicleUpdateUntilItIsClosed() throws Exception {
        User driver = account(VehicleType.CAR);
        TripResponse trip = trip(driver, future());
        Map<String, Object> changed = vehicleBody("CAR", "BLUE");

        mvc.perform(json(put("/api/account/vehicle"), changed)).andExpect(status().isUnauthorized());
        mvc.perform(json(put("/api/account/vehicle"), changed).with(user(driver.getEmail())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("vehicle_in_use"));
        assertEquals("White", vehicles.findByOwner_Id(driver.getId()).orElseThrow().getColor());

        as(driver, () -> publications.finishTrip(trip.id(), false));
        mvc.perform(json(put("/api/account/vehicle"), changed).with(user(driver.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.color").value("BLUE"))
                .andExpect(jsonPath("$.licensePlate").value(changed.get("licensePlate")));
        Vehicle saved = vehicles.findByOwner_Id(driver.getId()).orElseThrow();
        assertEquals("BLUE", saved.getColor());
        mvc.perform(get("/api/account").with(user(driver.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicle.color").value("BLUE"));
    }

    @Test
    void pastTripDoesNotBlockVehicleUpdateAndRulesMatchRegistration() throws Exception {
        User driver = account(VehicleType.CAR);
        User client = account(null);
        trip(driver, future());
        jdbc.update("update trips set departure_at = ? where driver_id = ?", OffsetDateTime.now().minusDays(1), driver.getId());

        Map<String, Object> porter = vehicleBody("PORTER", "WHITE");
        mvc.perform(json(put("/api/account/vehicle"), porter).with(user(driver.getEmail())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.loadCapacityKg").value("required"));
        porter.put("loadCapacityKg", 1000);
        porter.put("bodyType", "OPEN");
        mvc.perform(json(put("/api/account/vehicle"), porter).with(user(driver.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("PORTER"));

        mvc.perform(json(put("/api/account/vehicle"), vehicleBody("CAR", "WHITE")).with(user(client.getEmail())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("vehicle_required"));
        assertFalse(vehicles.existsByOwner_Id(client.getId()));
    }

    @Test
    void vehicleColorMustComeFromTheList() throws Exception {
        User driver = account(VehicleType.CAR);
        for (String color : List.of("Синий", "blue", "OTHER", "#0000FF")) {
            mvc.perform(json(put("/api/account/vehicle"), vehicleBody("CAR", color)).with(user(driver.getEmail())))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("validation_failed"))
                    .andExpect(jsonPath("$.fieldErrors.color").value("invalid_color"));
        }
        mvc.perform(json(put("/api/account/vehicle"), vehicleBody("CAR", "")).with(user(driver.getEmail())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.color").value("required"));
        assertEquals("White", vehicles.findByOwner_Id(driver.getId()).orElseThrow().getColor());

        mvc.perform(json(put("/api/account/vehicle"), vehicleBody("CAR", "LIGHT_BLUE")).with(user(driver.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.color").value("LIGHT_BLUE"));
        mvc.perform(get("/api/account").with(user(driver.getEmail())))
                .andExpect(jsonPath("$.vehicle.color").value("LIGHT_BLUE"));
    }

    @Test
    void swaggerVehicleExamplePassesValidation() throws Exception {
        User driver = account(VehicleType.CAR);
        byte[] docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        Object example = mapper.readTree(docs).at("/components/schemas/VehicleRequest/example");
        mvc.perform(json(put("/api/account/vehicle"), example).with(user(driver.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.color").value("WHITE"));
    }

    @Test
    void activeCargoOffersBlockVehicleUpdate() throws Exception {
        User client = account(null);
        User driver = account(VehicleType.PORTER);
        CargoRequestResponse cargo = cargo(client, future());
        UUID offer = as(driver, () -> offers.create(cargo.id(),
                new CargoOfferCreateRequest(new BigDecimal("2000"), null))).id();
        Map<String, Object> changed = vehicleBody("PORTER", "BLUE");
        changed.put("loadCapacityKg", 1000);
        changed.put("bodyType", "CLOSED");

        mvc.perform(json(put("/api/account/vehicle"), changed).with(user(driver.getEmail())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("vehicle_in_use"));
        as(client, () -> offers.accept(offer));
        mvc.perform(json(put("/api/account/vehicle"), changed).with(user(driver.getEmail())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("vehicle_in_use"));
        Departures.cargo(jdbc, cargo.id());
        as(driver, () -> publications.finishCargo(cargo.id(), true));
        mvc.perform(json(put("/api/account/vehicle"), changed).with(user(driver.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.color").value("BLUE"));
    }

    @Test
    void publicProfileHidesPrivateDataAndCountsCompletedTransports() throws Exception {
        User driver = account(VehicleType.CAR);
        User passenger = account(null);
        TripResponse trip = trip(driver, future());
        UUID request = as(passenger, () -> passengers.create(trip.id())).id();
        as(driver, () -> passengers.confirm(request));
        TripResponse cancelled = trip(driver, future());
        as(driver, () -> publications.finishTrip(cancelled.id(), false));

        mvc.perform(get("/api/users/{id}", driver.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(driver.getId().toString()))
                .andExpect(jsonPath("$.name").value("Profile test"))
                .andExpect(jsonPath("$.registeredAt").exists())
                .andExpect(jsonPath("$.vehicle.type").value("CAR"))
                .andExpect(jsonPath("$.vehicle.brand").value("Test"))
                .andExpect(jsonPath("$.vehicle.licensePlate").doesNotExist())
                .andExpect(jsonPath("$.vehicle.model").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.phone").doesNotExist())
                .andExpect(jsonPath("$.completedTransports").value(0))
                .andExpect(jsonPath("$.rating").isEmpty())
                .andExpect(jsonPath("$.reviewsCount").value(0));

        Departures.trip(jdbc, trip.id());
        as(driver, () -> publications.finishTrip(trip.id(), true));
        mvc.perform(get("/api/users/{id}", driver.getId()))
                .andExpect(jsonPath("$.completedTransports").value(1));
        mvc.perform(get("/api/users/{id}", passenger.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicle").isEmpty())
                .andExpect(jsonPath("$.completedTransports").value(1));
        mvc.perform(get("/api/users/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_found"));
    }

    @Test
    void completedCargoCountsForClientAndSelectedDriverOnly() throws Exception {
        User client = account(null);
        User driver = account(VehicleType.PORTER);
        User other = account(VehicleType.PORTER);
        CargoRequestResponse cargo = cargo(client, future());
        UUID chosen = as(driver, () -> offers.create(cargo.id(),
                new CargoOfferCreateRequest(new BigDecimal("2000"), null))).id();
        as(other, () -> offers.create(cargo.id(), new CargoOfferCreateRequest(new BigDecimal("1800"), null)));
        as(client, () -> offers.accept(chosen));
        Departures.cargo(jdbc, cargo.id());
        as(driver, () -> publications.finishCargo(cargo.id(), true));

        mvc.perform(get("/api/users/{id}", client.getId())).andExpect(jsonPath("$.completedTransports").value(1));
        mvc.perform(get("/api/users/{id}", driver.getId())).andExpect(jsonPath("$.completedTransports").value(1));
        mvc.perform(get("/api/users/{id}", other.getId())).andExpect(jsonPath("$.completedTransports").value(0));
    }

    @Test
    void completedTripCountsOnceForDriverAndIncludesParcelSender() {
        User driver = account(VehicleType.CAR);
        User passenger = account(null);
        User sender = account(null);
        TripResponse trip = trip(driver, future());
        UUID seat = as(passenger, () -> passengers.create(trip.id())).id();
        UUID parcel = as(sender, () -> parcels.create(trip.id(), new ParcelCreateRequest("Документы"))).id();
        as(driver, () -> passengers.confirm(seat));
        as(driver, () -> parcels.quote(parcel, new PriceRequest(new BigDecimal("200.00"))));
        as(sender, () -> parcels.accept(parcel));
        Departures.trip(jdbc, trip.id());
        as(driver, () -> publications.finishTrip(trip.id(), true));
        assertEquals(1, statistics.completedBy(driver.getId()));
        assertEquals(1, statistics.completedBy(passenger.getId()));
        assertEquals(1, statistics.completedBy(sender.getId()));
    }

    @Test
    void scopeSplitsTripsAndPassengerRequestsOnServer() throws Exception {
        User driver = account(VehicleType.CAR);
        User passenger = account(null);
        TripResponse trip = trip(driver, future());
        UUID request = as(passenger, () -> passengers.create(trip.id())).id();
        UUID parcel = as(passenger, () -> parcels.create(trip.id(), new ParcelCreateRequest("Документы"))).id();
        as(driver, () -> passengers.confirm(request));

        assertIds(List.of(trip.id()), as(driver, () -> publications.myTrips(MyScope.ACTIVE, 0, 20)).items(), TripResponse::id);
        assertTrue(as(driver, () -> publications.myTrips(MyScope.HISTORY, 0, 20)).items().isEmpty());
        assertIds(List.of(request), as(passenger, () -> passengers.findMine(MyScope.ACTIVE, 0, 20)).items(), PassengerRequestResponse::id);
        assertIds(List.of(parcel), as(passenger, () -> parcels.findMine(MyScope.ACTIVE, 0, 20)).items(), ParcelRequestResponse::id);

        mvc.perform(get("/api/my/activity").with(user(passenger.getEmail())).param("role", "client"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].route.from.localityKey").exists());
        mvc.perform(get("/api/my/activity")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/my/activity").with(user(passenger.getEmail())).param("size", "51"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/my/activity").with(user(passenger.getEmail())).param("role", "admin"))
                .andExpect(status().isBadRequest());
        Departures.trip(jdbc, trip.id());
        as(driver, () -> publications.finishTrip(trip.id(), true));

        assertTrue(as(driver, () -> publications.myTrips(MyScope.ACTIVE, 0, 20)).items().isEmpty());
        var history = as(driver, () -> publications.myTrips(MyScope.HISTORY, 0, 20));
        assertIds(List.of(trip.id()), history.items(), TripResponse::id);
        assertEquals(1, history.totalElements());
        assertTrue(as(passenger, () -> passengers.findMine(MyScope.ACTIVE, 0, 20)).items().isEmpty());
        assertIds(List.of(request), as(passenger, () -> passengers.findMine(MyScope.HISTORY, 0, 20)).items(), PassengerRequestResponse::id);
        assertIds(List.of(parcel), as(passenger, () -> parcels.findMine(MyScope.HISTORY, 0, 20)).items(), ParcelRequestResponse::id);
        var cards = as(driver, () -> activity.find("driver", "history", "orders", 0, 20));
        assertEquals(trip.id(), cards.items().get(0).reviewTripId());
        assertEquals(1, as(passenger, () -> passengers.findMine(null, 0, 20)).totalElements());
    }

    @Test
    void pastTripMovesToArchiveUnlessConfirmedTransportIsUnfinished() {
        User driver = account(VehicleType.CAR);
        User passenger = account(null);
        TripResponse empty = trip(driver, future());
        TripResponse future = trip(driver, future());
        TripResponse withPassenger = trip(driver, future());
        TripResponse withParcel = trip(driver, future());
        TripResponse withPending = trip(driver, future());
        UUID confirmed = as(passenger, () -> passengers.create(withPassenger.id())).id();
        as(driver, () -> passengers.confirm(confirmed));
        UUID parcel = as(passenger, () -> parcels.create(withParcel.id(), new ParcelCreateRequest("Документы"))).id();
        jdbc.update("update parcel_requests set status = 'CONFIRMED', price = 300 where id = ?", parcel);
        UUID pending = as(passenger, () -> passengers.create(withPending.id())).id();
        jdbc.update("update trips set departure_at = ? where id in (?, ?, ?, ?)", OffsetDateTime.now().minusHours(2),
                empty.id(), withPassenger.id(), withParcel.id(), withPending.id());

        List<UUID> active = List.of(withParcel.id(), withPassenger.id(), future.id());
        List<UUID> archived = List.of(withPending.id(), empty.id());
        assertIds(active, as(driver, () -> publications.myTrips(MyScope.ACTIVE, 0, 20)).items(), TripResponse::id);
        assertIds(archived, as(driver, () -> publications.myTrips(MyScope.HISTORY, 0, 20)).items(), TripResponse::id);
        var activeCards = as(driver, () -> activity.find("driver", "active", "publications", 0, 20));
        var archivedCards = as(driver, () -> activity.find("driver", "history", "publications", 0, 20));
        assertEquals(Set.copyOf(active), activeCards.items().stream().map(MyActivityResponse::targetId)
                .collect(java.util.stream.Collectors.toSet()));
        assertEquals(Set.copyOf(archived), archivedCards.items().stream().map(MyActivityResponse::targetId)
                .collect(java.util.stream.Collectors.toSet()));
        assertEquals(3, activeCards.totalElements());
        assertEquals(2, archivedCards.totalElements());
        assertTrue(archivedCards.items().stream().allMatch(card -> card.status().equals("EXPIRED")));

        assertEquals("PUBLISHED", jdbc.queryForObject("select status from trips where id = ?", String.class, empty.id()));
        assertEquals("CONFIRMED", jdbc.queryForObject("select status from passenger_requests where id = ?", String.class, confirmed));
        assertEquals("CONFIRMED", jdbc.queryForObject("select status from parcel_requests where id = ?", String.class, parcel));
        assertEquals("PENDING", jdbc.queryForObject("select status from passenger_requests where id = ?", String.class, pending));
        assertEquals(0, jdbc.queryForObject("select count(*) from balance_operations where driver_id = ?", Integer.class, driver.getId()));

        as(driver, () -> publications.finishTrip(withPassenger.id(), true));
        assertEquals("COMPLETED", jdbc.queryForObject("select status from passenger_requests where id = ?", String.class, confirmed));
        assertIds(List.of(withParcel.id(), future.id()), as(driver, () -> publications.myTrips(MyScope.ACTIVE, 0, 20)).items(), TripResponse::id);
        assertIds(List.of(withPending.id(), withPassenger.id(), empty.id()),
                as(driver, () -> publications.myTrips(MyScope.HISTORY, 0, 20)).items(), TripResponse::id);
    }

    @Test
    void scopeSplitsCargoRequestsAndOffersOnServer() throws Exception {
        User client = account(null);
        User driver = account(VehicleType.PORTER);
        CargoRequestResponse open = cargo(client, future());
        CargoRequestResponse expired = cargo(client, future());
        jdbc.update("update cargo_requests set departure_at = ? where id = ?", OffsetDateTime.now().minusHours(1), expired.id());
        UUID offer = as(driver, () -> offers.create(open.id(),
                new CargoOfferCreateRequest(new BigDecimal("2000"), null))).id();

        assertIds(List.of(open.id()), as(client, () -> publications.myCargo(MyScope.ACTIVE, 0, 20)).items(), CargoRequestResponse::id);
        assertIds(List.of(expired.id()), as(client, () -> publications.myCargo(MyScope.HISTORY, 0, 20)).items(), CargoRequestResponse::id);
        assertIds(List.of(offer), as(driver, () -> offers.findMine(MyScope.ACTIVE, 0, 20)).items(), CargoOfferResponse::id);

        as(client, () -> offers.accept(offer));
        assertIds(List.of(offer), as(driver, () -> offers.findMine(MyScope.ACTIVE, 0, 20)).items(), CargoOfferResponse::id);
        Departures.cargo(jdbc, open.id());
        as(driver, () -> publications.finishCargo(open.id(), true));

        assertTrue(as(driver, () -> offers.findMine(MyScope.ACTIVE, 0, 20)).items().isEmpty());
        assertIds(List.of(offer), as(driver, () -> offers.findMine(MyScope.HISTORY, 0, 20)).items(), CargoOfferResponse::id);
        assertTrue(as(client, () -> publications.myCargo(MyScope.ACTIVE, 0, 20)).items().isEmpty());
        assertEquals(2, as(client, () -> publications.myCargo(MyScope.HISTORY, 0, 20)).totalElements());
        var orders = as(client, () -> activity.find("client", "history", "orders", 0, 20));
        var listings = as(client, () -> activity.find("client", "history", "publications", 0, 20));
        assertEquals(1, orders.totalElements());
        assertEquals(2, listings.totalElements());
        assertEquals(open.id(), orders.items().get(0).targetId());

    }

    @Test
    void myListsRejectUnknownScopeAndRequireSession() throws Exception {
        User client = account(null);
        for (String path : List.of("/api/my/trips", "/api/my/cargo-requests", "/api/my/passenger-requests",
                "/api/my/parcel-requests", "/api/my/cargo-offers")) {
            mvc.perform(get(path).param("scope", "active")).andExpect(status().isUnauthorized());
            mvc.perform(get(path).param("scope", "all").with(user(client.getEmail())))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("invalid_request"));
            mvc.perform(get(path).param("scope", "history").with(user(client.getEmail())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(0));
        }
        assertThrows(ApiException.class, () -> MyScope.parse(""));
    }

    @Test
    void profilePagesAreServedToGuests() throws Exception {
        mvc.perform(get("/profile.html")).andExpect(status().isOk());
        mvc.perform(get("/user.html")).andExpect(status().isOk());
    }

    private <T> void assertIds(List<UUID> expected, List<T> items, java.util.function.Function<T, UUID> id) {
        assertEquals(expected, items.stream().map(id).toList());
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
    }

    private Map<String, Object> vehicleBody(String type, String color) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", type);
        body.put("brand", "Toyota");
        body.put("model", "Camry");
        body.put("licensePlate", "01KG" + UUID.randomUUID().toString().substring(0, 6));
        body.put("color", color);
        body.put("passengerCapacity", 2);
        body.put("loadCapacityKg", null);
        body.put("bodyType", null);
        return body;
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

    private User account(VehicleType vehicleType) {
        User user = new User();
        user.setName("Profile test");
        user.setEmail("profile-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone("+996700123456");
        user.addRole(role(RoleName.CLIENT));
        if (vehicleType != null) user.addRole(role(RoleName.DRIVER));
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        if (vehicleType != null) {
            Vehicle vehicle = new Vehicle();
            vehicle.setOwner(user);
            vehicle.setType(vehicleType);
            vehicle.setBrand("Test");
            vehicle.setModel("Car");
            vehicle.setColor("White");
            vehicle.setLicensePlate("P" + UUID.randomUUID().toString().substring(0, 8));
            vehicle.setPassengerCapacity(4);
            if (vehicleType != VehicleType.CAR && vehicleType != VehicleType.MINIVAN) {
                vehicle.setLoadCapacityKg(new BigDecimal("1000.000"));
                vehicle.setBodyType(BodyType.OPEN);
            }
            vehicles.saveAndFlush(vehicle);
        }
        return user;
    }

    private Role role(RoleName name) {
        return roles.findByRoleName(name).orElseThrow();
    }

    private TripResponse trip(User driver, OffsetDateTime departure) {
        return as(driver, () -> publications.createTrip(new TripCreateRequest(null, location("A"), location("B"),
                departure, 2, true, false, null, new BigDecimal("700"))));
    }

    private CargoRequestResponse cargo(User client, OffsetDateTime departure) {
        return as(client, () -> publications.createCargo(new CargoRequestCreateRequest(location("A"), location("B"),
                departure, "Мебель", VehicleType.PORTER, new BigDecimal("100.000"), "1 x 1 x 1",
                new BigDecimal("2000"), null)));
    }

    private LocationRequest location(String label) {
        return new LocationRequest(label, new BigDecimal("42.87"), new BigDecimal("74.59"), routeKey, "Бишкек");
    }

    private static OffsetDateTime future() {
        return OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(1);
    }
}
