package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import kg.attractor.sapargo.service.FreeTransportService;
import kg.attractor.sapargo.service.FreeTransportRequestService;
import kg.attractor.sapargo.service.VehicleService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class FreeTransportIntegrationTest {
    private static final ZoneId BISHKEK = ZoneId.of("Asia/Bishkek");
    private static final BigDecimal AGREED = new BigDecimal("1500");
    @Autowired kg.attractor.sapargo.service.TransportStatisticsService statistics;
    @Autowired kg.attractor.sapargo.service.impl.MyActivityService activity;
    @Autowired FreeTransportService transports;
    @Autowired FreeTransportRequestService requests;
    @Autowired VehicleService vehicleService;
    @Autowired TransactionTemplate transactions;
    @Autowired UserRepository users;
    @Autowired VehicleRepository vehicles;
    @Autowired RoleRepository roles;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    private final List<UUID> testUsers = new ArrayList<>();
    private final String key = "free-test:" + UUID.randomUUID();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (UUID id : testUsers) {
            jdbc.update("delete from free_transport_requests where client_id = ? or free_transport_id in (select id from free_transports where driver_id = ?)", id, id);
            jdbc.update("delete from free_transports where driver_id = ?", id);
            jdbc.update("delete from vehicles where owner_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    @Test
    void httpCreatesReloadsAndFindsBothPublicationModesWithoutContacts() throws Exception {
        User driver = createUser(true, "+996700123456");
        for (FreeTransportMode mode : FreeTransportMode.values()) {
            var request = request(mode, day(3), day(5));
            String body = mvc.perform(post("/api/free-transports").with(user(driver.getEmail())).with(csrf())
                            .contentType("application/json").content(json.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.driver.id").value(driver.getId().toString()))
                    .andExpect(jsonPath("$.driver.phone").doesNotExist())
                    .andExpect(jsonPath("$.vehicle.licensePlate").doesNotExist())
                    .andReturn().getResponse().getContentAsString();
            UUID id = UUID.fromString(json.readTree(body).path("id").asString());
            var loaded = transports.findById(id);
            assertEquals(mode, loaded.mode());
            assertEquals(day(3), loaded.availableFrom());
            assertEquals(day(5), loaded.availableUntil());
            assertEquals("Мебель", loaded.conditions());
            assertEquals(VehicleType.PORTER, loaded.vehicle().type());
            assertTrue(loaded.active());
            assertNotNull(loaded.createdAt());
            if (mode == FreeTransportMode.AREA) {
                assertNull(loaded.price());
                assertNull(loaded.from());
                assertNull(loaded.to());
                assertEquals(key, loaded.area().localityKey());
            } else {
                assertEquals(new BigDecimal("2000.00"), loaded.price());
                assertNull(loaded.area());
            }
            mvc.perform(get("/api/free-transports/" + id)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.driver.email").doesNotExist())
                    .andExpect(jsonPath("$.driver.phone").doesNotExist())
                    .andExpect(jsonPath("$.vehicle.licensePlate").doesNotExist());
            String filter = mode == FreeTransportMode.AREA ? "areaLocalityKey" : "fromLocalityKey";
            mvc.perform(get("/api/free-transports").param(filter, key).param("date", day(4).toLocalDate().toString())
                            .param("vehicleType", "PORTER")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.items[0].id").value(id.toString()));
        }
    }

    @Test
    void searchUsesIntervalIntersectionAndCombinesGeographyAndVehicleFilters() {
        User driver = createUser(true, "+996700123456");
        var route = create(driver, FreeTransportMode.ROUTE, day(3).plusHours(23), day(5));
        var area = create(driver, FreeTransportMode.AREA, day(3), day(5));
        var result = transports.search(null, " " + key + " ", key + ":to", null,
                day(4).toLocalDate(), VehicleType.PORTER, 0, 20);
        assertEquals(1, result.totalElements());
        assertEquals(route.id(), result.items().get(0).id());
        assertEquals(2, transports.search(null, key, null, null, day(3).toLocalDate(), null, 0, 20).totalElements());
        var local = transports.search(null, key, key, null, day(3).toLocalDate(), null, 0, 20);
        assertEquals(1, local.totalElements());
        assertEquals(area.id(), local.items().get(0).id());
        var routes = transports.search(FreeTransportMode.ROUTE, key, null, null, day(3).toLocalDate(), null, 0, 20);
        assertEquals(1, routes.totalElements());
        assertEquals(route.id(), routes.items().get(0).id());
        assertEquals(0, transports.search(null, key, null, null, day(5).toLocalDate(), null, 0, 20).totalElements());
        assertEquals(0, transports.search(null, key, null, null, day(2).toLocalDate(), null, 0, 20).totalElements());
        assertEquals(0, transports.search(null, key, "other", null, null, null, 0, 20).totalElements());
        assertEquals(0, transports.search(null, key, null, null, null, VehicleType.CAR, 0, 20).totalElements());
        var areas = transports.search(FreeTransportMode.AREA, null, null, key, day(4).toLocalDate(), null, 0, 20);
        assertEquals(1, areas.totalElements());
        assertEquals(area.id(), areas.items().get(0).id());
        assertEquals(0, transports.search(null, key, null, null, LocalDate.now(BISHKEK).minusDays(1), null, 0, 20).totalElements());
    }

    @Test
    void withdrawnAndExpiredStayInOwnerHistoryButLeaveSearch() {
        User driver = createUser(true, "+996700123456");
        User other = createUser(false, "+996700654321");
        var active = create(driver, FreeTransportMode.ROUTE, day(3), day(4));
        var removed = create(driver, FreeTransportMode.ROUTE, day(3), day(4));
        var expired = create(driver, FreeTransportMode.ROUTE, day(3), day(4));
        as(driver, () -> transports.withdraw(removed.id()));
        expire(expired.id());
        var results = transports.search(null, key, null, null, null, null, 0, 20);
        assertEquals(1, results.totalElements());
        assertEquals(active.id(), results.items().get(0).id());
        assertEquals(3, as(driver, () -> transports.findMine(null, 0, 20)).totalElements());
        assertEquals(1, as(driver, () -> transports.findMine(MyScope.ACTIVE, 0, 20)).totalElements());
        assertEquals(2, as(driver, () -> transports.findMine(MyScope.HISTORY, 0, 20)).totalElements());
        assertEquals(0, as(other, () -> transports.findMine(null, 0, 20)).totalElements());
        assertEquals(FreeTransportStatus.OPEN, transports.findById(expired.id()).status());
        assertFalse(transports.findById(expired.id()).active());
        assertEquals("publication_closed", assertThrows(ApiException.class,
                () -> as(driver, () -> transports.withdraw(expired.id()))).getCode());
    }

    @Test
    void equalStartTimesHaveStablePagesAndAccurateTotals() {
        User driver = createUser(true, "+996700123456");
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) ids.add(create(driver, FreeTransportMode.ROUTE, day(3), day(4)).id());
        ids.sort(Comparator.comparing(UUID::toString));
        for (int page = 0; page < 3; page++) {
            var result = transports.search(null, key, null, null, null, null, page, 1);
            assertEquals(3, result.totalElements());
            assertEquals(ids.get(page), result.items().get(0).id());
        }
        assertTrue(transports.search(null, key, null, null, null, null, 3, 1).items().isEmpty());
    }

    @Test
    void authorOnlyWithdrawalIsIdempotentEvenAfterExpiry() throws Exception {
        User driver = createUser(true, "+996700123456");
        User other = createUser(false, "+996700654321");
        var created = create(driver, FreeTransportMode.AREA, day(3), day(4));
        mvc.perform(post("/api/free-transports/" + created.id() + "/withdraw")
                        .with(user(other.getEmail())).with(csrf()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("forbidden"));
        var first = as(driver, () -> transports.withdraw(created.id()));
        var repeated = as(driver, () -> transports.withdraw(created.id()));
        assertEquals(first.updatedAt(), repeated.updatedAt());
        expire(created.id());
        assertEquals(first.updatedAt(), as(driver, () -> transports.withdraw(created.id())).updatedAt());
        mvc.perform(post("/api/free-transports/" + created.id() + "/withdraw")
                        .with(user(other.getEmail())).with(csrf())).andExpect(status().isForbidden());
        assertEquals("WITHDRAWN", jdbc.queryForObject("select status from free_transports where id = ?", String.class, created.id()));
    }

    @Test
    void simultaneousWithdrawalsReturnTheSameCommittedState() throws Exception {
        User driver = createUser(true, "+996700123456");
        var created = create(driver, FreeTransportMode.ROUTE, day(3), day(4));
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<String> withdraw = () -> {
            ready.countDown();
            assertTrue(start.await(10, TimeUnit.SECONDS));
            return mvc.perform(post("/api/free-transports/" + created.id() + "/withdraw")
                            .with(user(driver.getEmail())).with(csrf())).andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("WITHDRAWN"))
                    .andReturn().getResponse().getContentAsString();
        };
        try {
            var first = pool.submit(withdraw);
            var second = pool.submit(withdraw);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            var one = json.readTree(first.get(20, TimeUnit.SECONDS));
            var two = json.readTree(second.get(20, TimeUnit.SECONDS));
            assertEquals(one.path("updatedAt"), two.path("updatedAt"));
            assertEquals(one.path("id"), two.path("id"));
        } finally {
            start.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
        assertEquals(1, as(driver, () -> transports.findMine(MyScope.HISTORY, 0, 20)).totalElements());
        assertEquals(0, transports.search(null, key, null, null, null, null, 0, 20).totalElements());
    }

    @Test
    void invalidCreatesDoNotPersistAndValidRequestStillWorks() throws Exception {
        User client = createUser(false, "+996700123456");
        User noPhone = createUser(true, null);
        User driver = createUser(true, "+996700654321");
        String valid = json.writeValueAsString(request(FreeTransportMode.ROUTE, day(3), day(4)));
        mvc.perform(post("/api/free-transports").with(user(client.getEmail())).with(csrf())
                        .contentType("application/json").content(valid))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("vehicle_required"));
        mvc.perform(post("/api/free-transports").with(user(noPhone.getEmail())).with(csrf())
                        .contentType("application/json").content(valid))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("phone_required"));
        var bad = request(FreeTransportMode.ROUTE, day(3), day(2));
        mvc.perform(post("/api/free-transports").with(user(driver.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(bad)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.availableUntil").value("invalid"));
        var wrongOffset = request(FreeTransportMode.ROUTE, day(3).withOffsetSameInstant(java.time.ZoneOffset.UTC), day(4));
        mvc.perform(post("/api/free-transports").with(user(driver.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(wrongOffset)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.availableFrom").value("invalid"));
        assertEquals(0, as(driver, () -> transports.findMine(null, 0, 20)).totalElements());
        mvc.perform(post("/api/free-transports").with(user(driver.getEmail())).with(csrf())
                        .contentType("application/json").content(valid)).andExpect(status().isCreated());
        mvc.perform(get("/api/free-transports/" + UUID.randomUUID()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("not_found"));
    }

    @Test
    void databaseConstraintsRejectInconsistentModesPricesAndPeriods() {
        User driver = createUser(true, "+996700123456");
        var route = create(driver, FreeTransportMode.ROUTE, day(3), day(4));
        var area = create(driver, FreeTransportMode.AREA, day(3), day(4));
        var persistedRoute = transports.findById(route.id());
        var persistedArea = transports.findById(area.id());
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update free_transports set mode = 'AREA' where id = ?", route.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update free_transports set available_until = available_from where id = ?", route.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update free_transports set price = -1 where id = ?", route.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update free_transports set price = 1 where id = ?", area.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update free_transports set area_latitude = 91 where id = ?", area.id()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update free_transports set area_locality_key = null where id = ?", area.id()));
        assertEquals(persistedRoute, transports.findById(route.id()));
        assertEquals(persistedArea, transports.findById(area.id()));
    }

    @Test
    void acceptedRequestLeavesSearchClosesOthersAndSurvivesWithdrawalAndExpiry() {
        User driver = createUser(true, "+996700123456");
        User first = createUser(false, "+996700123457");
        User second = createUser(false, "+996700123458");
        var transport = create(driver, FreeTransportMode.AREA, day(1), day(3));
        var chosen = send(first, transport.id());
        var other = send(second, transport.id());
        assertEquals(1, transports.findByDriver(driver.getId(), 0, 20).totalElements());
        assertEquals(FreeTransportRequestStatus.ACCEPTED, as(driver, () -> requests.accept(chosen.id(), AGREED)).status());
        assertEquals(FreeTransportRequestStatus.ACCEPTED, as(driver, () -> requests.accept(chosen.id(), AGREED)).status());
        assertFalse(transports.findById(transport.id()).active());
        assertEquals(0, transports.findByDriver(driver.getId(), 0, 20).totalElements());
        assertEquals(FreeTransportRequestStatus.CLOSED,
                as(second, () -> requests.findMine(MyScope.HISTORY, transport.id(), 0, 20)).items().get(0).status());
        assertEquals(other.id(), as(second, () -> requests.findMine(MyScope.HISTORY, transport.id(), 0, 20)).items().get(0).id());
        as(driver, () -> transports.withdraw(transport.id()));
        expire(transport.id());
        assertEquals(1, as(first, () -> requests.findMine(MyScope.ACTIVE, transport.id(), 0, 20)).totalElements());
        assertEquals(driver.getPhone(), as(first, () -> requests.getContacts(chosen.id())).driver().phone());
        assertEquals("@test_carrier", as(first, () -> requests.getContacts(chosen.id())).driver().telegramContact());
        Departures.freeTransportRequest(jdbc, chosen.id());
        assertEquals(FreeTransportRequestStatus.COMPLETED, as(driver, () -> requests.complete(chosen.id())).status());
        assertEquals(1, statistics.completedBy(driver.getId()));
        assertEquals(1, statistics.completedBy(first.getId()));
        assertEquals(0, statistics.completedBy(second.getId()));
        var history = as(first, () -> activity.find("client", "history", "orders", 0, 20)).items().get(0);
        assertEquals("freeTransportRequest", history.review().type());
        assertEquals(FreeTransportMode.AREA.name(), history.route().mode());
        assertNotNull(history.route().area());
        assertEquals(FreeTransportStatus.COMPLETED, transports.findById(transport.id()).status());
        assertEquals(0, as(first, () -> requests.findMine(MyScope.ACTIVE, transport.id(), 0, 20)).totalElements());
        assertEquals(1, as(first, () -> requests.findMine(MyScope.HISTORY, transport.id(), 0, 20)).totalElements());
        assertEquals(FreeTransportRequestStatus.COMPLETED, as(driver, () -> requests.complete(chosen.id())).status());
    }

    @Test
    void rejectionAllowsNewRequestAndDriverCanCancelAcceptedOrder() {
        User driver = createUser(true, "+996700123456");
        User client = createUser(false, "+996700123457");
        var transport = create(driver, FreeTransportMode.AREA, day(1), day(3));
        var request = send(client, transport.id());
        assertEquals(FreeTransportRequestStatus.REJECTED, as(driver, () -> requests.reject(request.id())).status());
        assertEquals(FreeTransportRequestStatus.REJECTED, as(driver, () -> requests.reject(request.id())).status());
        assertTrue(transports.findById(transport.id()).active());
        var next = send(client, transport.id());
        as(driver, () -> requests.accept(next.id(), AGREED));
        assertEquals(FreeTransportRequestStatus.CANCELLED, as(driver, () -> requests.cancel(next.id())).status());
        assertEquals(FreeTransportStatus.WITHDRAWN, transports.findById(transport.id()).status());
    }

    @Test
    void cancellationDoesNotReopenBookedTransportAndRemovesContacts() {
        User driver = createUser(true, "+996700123456");
        User client = createUser(false, "+996700123457");
        var transport = create(driver, FreeTransportMode.AREA, day(1), day(3));
        var request = send(client, transport.id());
        assertEquals(FreeTransportRequestStatus.CANCELLED, as(client, () -> requests.cancel(request.id())).status());
        assertTrue(transports.findById(transport.id()).active());
        var next = send(client, transport.id());
        as(driver, () -> requests.accept(next.id(), AGREED));
        assertEquals(FreeTransportRequestStatus.CANCELLED, as(client, () -> requests.cancel(next.id())).status());
        assertEquals(FreeTransportRequestStatus.CANCELLED, as(driver, () -> requests.cancel(next.id())).status());
        assertEquals(FreeTransportStatus.WITHDRAWN, transports.findById(transport.id()).status());
        assertEquals("contacts_unavailable", assertThrows(ApiException.class,
                () -> as(client, () -> requests.getContacts(next.id()))).getCode());
        assertThrows(ApiException.class, () -> as(driver, () -> requests.complete(next.id())));
        assertThrows(ApiException.class, () -> send(client, transport.id()));
    }

    @Test
    void pendingRequestsCloseOnWithdrawalExpiryAndPastRequestedDate() {
        User driver = createUser(true, "+996700123456");
        User client = createUser(false, "+996700123457");
        for (String reason : List.of("withdraw", "expire", "past-date")) {
            var transport = create(driver, FreeTransportMode.AREA, day(1), day(3));
            var request = send(client, transport.id());
            if (reason.equals("withdraw")) as(driver, () -> transports.withdraw(transport.id()));
            if (reason.equals("expire")) expire(transport.id());
            if (reason.equals("past-date")) jdbc.update("update free_transport_requests set requested_date = ? where id = ?",
                    day(-1).toLocalDate(), request.id());
            assertEquals(0, as(client, () -> requests.findMine(MyScope.ACTIVE, transport.id(), 0, 20)).totalElements());
            assertEquals(FreeTransportRequestStatus.CLOSED,
                    as(client, () -> requests.findMine(MyScope.HISTORY, transport.id(), 0, 20)).items().get(0).status());
            assertThrows(ApiException.class, () -> as(driver, () -> requests.accept(request.id(), AGREED)));
            if (reason.equals("past-date")) assertNotEquals(request.id(), send(client, transport.id()).id());
        }
    }

    @Test
    void requestValidationAndAccessAreEnforcedOverHttp() throws Exception {
        User driver = createUser(true, "+996700123456");
        User client = createUser(false, "+996700123457");
        User outsider = createUser(false, "+996700123458");
        User noPhone = createUser(false, null);
        var transport = create(driver, FreeTransportMode.AREA, day(1), day(3));
        String url = "/api/free-transports/" + transport.id() + "/requests";
        var body = new FreeTransportRequestCreateRequest(day(2).toLocalDate(), "Стол и два стула", null);
        String valid = json.writeValueAsString(body);
        mvc.perform(post(url).with(csrf()).contentType("application/json").content(valid)).andExpect(status().isUnauthorized());
        mvc.perform(post(url).with(user(client.getEmail())).contentType("application/json").content(valid)).andExpect(status().isForbidden());
        mvc.perform(post(url).with(user(driver.getEmail())).with(csrf()).contentType("application/json").content(valid))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("self_request"));
        mvc.perform(post(url).with(user(noPhone.getEmail())).with(csrf()).contentType("application/json").content(valid))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("phone_required"));
        for (LocalDate date : List.of(day(0).toLocalDate(), day(3).toLocalDate())) {
            mvc.perform(post(url).with(user(client.getEmail())).with(csrf()).contentType("application/json")
                            .content(json.writeValueAsString(new FreeTransportRequestCreateRequest(date, "Стол", null))))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.date").value("outside_availability"));
        }
        mvc.perform(post(url).with(user(client.getEmail())).with(csrf()).contentType("application/json")
                        .content(json.writeValueAsString(new FreeTransportRequestCreateRequest(day(2).toLocalDate(), "я".repeat(1001), null))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.description").value("too_long"));
        mvc.perform(post(url).with(user(client.getEmail())).with(csrf()).contentType("application/json").content(valid))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.client.phone").doesNotExist())
                .andExpect(jsonPath("$.client.email").doesNotExist());
        mvc.perform(post(url).with(user(client.getEmail())).with(csrf()).contentType("application/json").content(valid))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("duplicate_request"));
        var request = as(client, () -> requests.findMine(null, transport.id(), 0, 20)).items().get(0);
        String actions = "/api/free-transport-requests/" + request.id();
        mvc.perform(get(url).with(user(client.getEmail()))).andExpect(status().isForbidden());
        for (String action : List.of("accept", "reject", "complete")) {
            mvc.perform(post(actions + "/" + action).with(user(client.getEmail())).with(csrf())).andExpect(status().isForbidden());
        }
        mvc.perform(post(actions + "/cancel").with(user(outsider.getEmail())).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get(actions + "/contacts").with(user(client.getEmail()))).andExpect(status().isConflict());
        as(driver, () -> requests.accept(request.id(), AGREED));
        mvc.perform(get(actions + "/contacts").with(user(outsider.getEmail()))).andExpect(status().isNotFound());
        mvc.perform(get(actions + "/contacts").with(user(client.getEmail()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.driver.phone").value(driver.getPhone()));
        mvc.perform(get("/api/users/" + driver.getId() + "/free-transports")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void concurrentAcceptsChooseExactlyOneRequest() throws Exception {
        User driver = createUser(true, "+996700123456");
        User first = createUser(false, "+996700123457");
        User second = createUser(false, "+996700123458");
        var transport = create(driver, FreeTransportMode.AREA, day(1), day(3));
        var requestIds = List.of(send(first, transport.id()).id(), send(second, transport.id()).id());
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var futures = requestIds.stream().map(id -> pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                try {
                    as(driver, () -> requests.accept(id, AGREED));
                    return true;
                } catch (ApiException exception) {
                    assertEquals(409, exception.getStatus().value());
                    return false;
                }
            })).toList();
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            int accepted = 0;
            for (var future : futures) if (future.get(15, TimeUnit.SECONDS)) accepted++;
            assertEquals(1, accepted);
            var states = as(driver, () -> requests.findByTransport(transport.id(), 0, 20)).items()
                    .stream().map(FreeTransportRequestResponse::status).toList();
            assertEquals(1, states.stream().filter(status -> status == FreeTransportRequestStatus.ACCEPTED).count());
            assertEquals(1, states.stream().filter(status -> status == FreeTransportRequestStatus.CLOSED).count());
        } finally {
            start.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void vehicleChangesRequireAllOpenPublicationsToBeWithdrawnOrExpired() {
        User driver = createUser(true, "+996700123456");
        var first = create(driver, FreeTransportMode.AREA, day(1), day(3));
        var second = create(driver, FreeTransportMode.ROUTE, day(1), day(3));

        assertVehicleInUse(driver);
        as(driver, () -> transports.withdraw(first.id()));
        assertVehicleInUse(driver);
        expire(second.id());

        assertEquals("Updated model", vehicleService.update(driver, changedVehicle(driver)).getModel());
    }

    @Test
    void acceptedOrdersKeepVehicleLockedAfterWithdrawalAndExpiry() {
        for (boolean complete : List.of(false, true)) {
            User driver = createUser(true, "+996700123456");
            User client = createUser(false, "+996700123457");
            var transport = create(driver, FreeTransportMode.AREA, day(1), day(3));
            var request = send(client, transport.id());
            as(driver, () -> requests.accept(request.id(), AGREED));
            assertVehicleInUse(driver);

            as(driver, () -> transports.withdraw(transport.id()));
            expire(transport.id());
            assertVehicleInUse(driver);
            Departures.freeTransportRequest(jdbc, request.id());
            if (complete) as(driver, () -> requests.complete(request.id()));
            else as(client, () -> requests.cancel(request.id()));

            assertEquals("Updated model", vehicleService.update(driver, changedVehicle(driver)).getModel());
        }
    }

    @Test
    void vehicleEditWaitsForPublicationCreationAndThenRejectsIt() throws Exception {
        User driver = createUser(true, "+996700123456");
        var created = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        var editing = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var publication = pool.submit(() -> transactions.execute(status -> {
                var result = create(driver, FreeTransportMode.AREA, day(1), day(3));
                created.countDown();
                await(commit);
                return result;
            }));
            assertTrue(created.await(10, TimeUnit.SECONDS));
            var edit = pool.submit(() -> {
                editing.countDown();
                return vehicleService.update(driver, changedVehicle(driver));
            });
            assertTrue(editing.await(5, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> edit.get(250, TimeUnit.MILLISECONDS));
            commit.countDown();
            publication.get(10, TimeUnit.SECONDS);
            var failure = assertThrows(ExecutionException.class,
                    () -> edit.get(10, TimeUnit.SECONDS));
            assertEquals("vehicle_in_use", assertInstanceOf(ApiException.class, failure.getCause()).getCode());
            assertEquals("Porter", vehicles.findByOwner_Id(driver.getId()).orElseThrow().getModel());
        } finally {
            commit.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void publicationCreationWaitsForVehicleEditAndUsesCommittedVehicle() throws Exception {
        User driver = createUser(true, "+996700123456");
        var edited = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        var publishing = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var edit = pool.submit(() -> transactions.execute(status -> {
                var result = vehicleService.update(driver, changedVehicle(driver));
                edited.countDown();
                await(commit);
                return result;
            }));
            assertTrue(edited.await(10, TimeUnit.SECONDS));
            var publication = pool.submit(() -> {
                publishing.countDown();
                return create(driver, FreeTransportMode.AREA, day(1), day(3));
            });
            assertTrue(publishing.await(5, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> publication.get(250, TimeUnit.MILLISECONDS));
            commit.countDown();
            edit.get(10, TimeUnit.SECONDS);
            assertEquals("Updated model", publication.get(10, TimeUnit.SECONDS).vehicle().model());
        } finally {
            commit.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    private void assertVehicleInUse(User driver) {
        ApiException exception = assertThrows(ApiException.class,
                () -> vehicleService.update(driver, changedVehicle(driver)));
        assertEquals(409, exception.getStatus().value());
        assertEquals("vehicle_in_use", exception.getCode());
        assertEquals("Porter", vehicles.findByOwner_Id(driver.getId()).orElseThrow().getModel());
    }

    private VehicleRequest changedVehicle(User driver) {
        Vehicle vehicle = vehicles.findByOwner_Id(driver.getId()).orElseThrow();
        return new VehicleRequest(vehicle.getType(), vehicle.getBrand(), "Updated model",
                vehicle.getLicensePlate(), vehicle.getColor(), vehicle.getPassengerCapacity(),
                vehicle.getLoadCapacityKg(), vehicle.getBodyType());
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }

    private FreeTransportRequestResponse send(User client, UUID transportId) {
        return as(client, () -> requests.create(transportId,
                new FreeTransportRequestCreateRequest(day(2).toLocalDate(), "Стол и два стула", "Помощь с погрузкой")));
    }

    private FreeTransportResponse create(User driver, FreeTransportMode mode, OffsetDateTime start, OffsetDateTime end) {
        return as(driver, () -> transports.create(request(mode, start, end)));
    }

    private FreeTransportCreateRequest request(FreeTransportMode mode, OffsetDateTime start, OffsetDateTime end) {
        LocationRequest from = new LocationRequest(" Бишкек ", new BigDecimal("42.87"), new BigDecimal("74.59"), key, "Бишкек");
        LocationRequest to = new LocationRequest("Нарын", new BigDecimal("41.43"), new BigDecimal("75.99"), key + ":to", "Нарын");
        boolean route = mode == FreeTransportMode.ROUTE;
        return new FreeTransportCreateRequest(mode, route ? from : null, route ? to : null, route ? null : from,
                start, end, " Мебель ", route ? FreeTransportPriceUnit.PER_TRIP : FreeTransportPriceUnit.NEGOTIABLE,
                route ? new BigDecimal("2000") : null, ContactMethod.TELEGRAM, "@test_carrier");
    }

    private User createUser(boolean withVehicle, String phone) {
        User user = new User();
        user.setName("Free transport test");
        user.setEmail("free-transport-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone(phone);
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        if (withVehicle) user.addRole(roles.findByRoleName(RoleName.DRIVER).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        if (withVehicle) {
            Vehicle vehicle = new Vehicle();
            vehicle.setOwner(user);
            vehicle.setType(VehicleType.PORTER);
            vehicle.setBrand("Hyundai");
            vehicle.setModel("Porter");
            vehicle.setColor("White");
            vehicle.setLicensePlate("FREE-" + UUID.randomUUID().toString().substring(0, 8));
            vehicle.setPassengerCapacity(2);
            vehicle.setLoadCapacityKg(new BigDecimal("1000"));
            vehicle.setBodyType(BodyType.CLOSED);
            vehicles.saveAndFlush(vehicle);
        }
        return user;
    }

    private void expire(UUID id) {
        jdbc.update("update free_transports set available_from = ?, available_until = ? where id = ?",
                OffsetDateTime.now(BISHKEK).minusHours(2), OffsetDateTime.now(BISHKEK).minusHours(1), id);
    }

    private static OffsetDateTime day(int offset) {
        return LocalDate.now(BISHKEK).plusDays(offset).atStartOfDay(BISHKEK).toOffsetDateTime();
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
