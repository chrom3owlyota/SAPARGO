package kg.attractor.sapargo;

import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.dto.ParcelOrderCreateRequest;
import kg.attractor.sapargo.dto.ParcelOrderResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.service.ParcelOrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ParcelOrderIntegrationTest {
    private static final List<String> PARCEL_CATEGORIES =
            List.of("DOCUMENTS", "CLOTHES", "PHONE", "PARTS", "BOX", "FOOD", "OTHER");
    @Autowired ParcelOrderService orders;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    private final List<UUID> testUsers = new ArrayList<>();
    private final String routeKey = "parcel-test:" + UUID.randomUUID();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (UUID id : testUsers) {
            jdbc.update("delete from parcel_orders where sender_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    @Test
    void createsAndReloadsAllFieldsWithoutVehicle() {
        User sender = createUser("+996700123456");
        ParcelOrderResponse created = as(sender, () -> orders.create(request(today())));
        assertNotNull(created.id());
        assertNotNull(created.createdAt());
        assertEquals(6 * 60 * 60, created.createdAt().getOffset().getTotalSeconds());
        ParcelOrderResponse loaded = orders.findById(created.id());
        assertEquals(sender.getId(), loaded.sender().id());
        assertEquals("Бишкек", loaded.from().label());
        assertEquals(routeKey, loaded.from().localityKey());
        assertEquals("Каракол", loaded.to().label());
        assertEquals("CLOTHES", loaded.category());
        assertEquals("Коробка с одеждой", loaded.description());
        assertEquals(new BigDecimal("3.000"), loaded.weightKg());
        assertEquals("40 x 30 x 20 см", loaded.dimensions());
        assertEquals(new BigDecimal("300.00"), loaded.budget());
        assertEquals(today(), loaded.date());
        assertEquals(ParcelOrderStatus.OPEN, loaded.status());
        assertTrue(loaded.active());
        assertEquals("CLOTHES", jdbc.queryForObject(
                "select category from parcel_orders where id = ?", String.class, loaded.id()));
    }

    @Test
    void acceptsZeroBudgetAndOptionalDimensions() {
        User sender = createUser("+996700123456");
        var base = request(today());
        var input = new ParcelOrderCreateRequest(base.from(), base.to(), base.category(), base.description(),
                new BigDecimal("0.001"), "  ", base.date(), BigDecimal.ZERO);
        var result = as(sender, () -> orders.create(input));
        assertNull(result.dimensions());
        assertEquals(new BigDecimal("0.00"), result.budget());
        assertEquals(new BigDecimal("0.001"), result.weightKg());
    }

    @Test
    void httpRoundTripsOptionalTimeAndClearsItOnUpdate() throws Exception {
        User sender = createUser("+996700123456");
        var base = request(today().plusDays(1));
        var timed = new ParcelOrderCreateRequest(base.from(), base.to(), base.category(), base.description(),
                base.weightKg(), base.dimensions(), base.date(), base.budget(), null, null, null, LocalTime.of(12, 30));
        String created = mvc.perform(post("/api/parcel-orders").with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(timed)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.time").value("12:30"))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(json.readTree(created).path("id").asString());
        mvc.perform(get("/api/parcel-orders/" + id))
                .andExpect(status().isOk()).andExpect(jsonPath("$.time").value("12:30"));
        assertEquals(LocalTime.of(12, 30), jdbc.queryForObject(
                "select delivery_time from parcel_orders where id = ?", LocalTime.class, id));
        mvc.perform(put("/api/parcel-orders/" + id).with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(base)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.time").doesNotExist());
        assertNull(orders.findById(id).time());
    }

    @Test
    void requiresPhoneAndRejectsPastDateWithoutSaving() {
        User noPhone = createUser(null);
        expect(409, "phone_required", () -> as(noPhone, () -> orders.create(request(today()))));
        assertEquals(0, as(noPhone, () -> orders.findMine(0, 20)).totalElements());
        User sender = createUser("+996700123456");
        ApiException error = expect(400, "validation_failed",
                () -> as(sender, () -> orders.create(request(today().minusDays(1)))));
        assertEquals("invalid", error.getFieldErrors().get("date"));
        assertEquals(0, as(sender, () -> orders.findMine(0, 20)).totalElements());
    }

    @Test
    void searchCombinesFiltersAndExcludesCancelledAndExpired() {
        User sender = createUser("+996700123456");
        var first = create(sender, today());
        var second = create(sender, today().plusDays(1));
        var cancelled = create(sender, today());
        as(sender, () -> orders.cancel(cancelled.id()));
        var expired = create(sender, today());
        jdbc.update("update parcel_orders set delivery_date = ? where id = ?", today().minusDays(1), expired.id());
        var page = orders.search(" " + routeKey + " ", routeKey + ":to", null, 0, 1);
        assertEquals(2, page.totalElements());
        assertEquals(first.id(), page.items().get(0).id());
        assertEquals(second.id(), orders.search(routeKey, null, null, 1, 1).items().get(0).id());
        assertEquals(second.id(), orders.search(routeKey, routeKey + ":to", second.date(), 0, 20).items().get(0).id());
        assertEquals(0, orders.search(routeKey + ":to", routeKey, null, 0, 20).totalElements());
        assertEquals(0, orders.search(routeKey, "other", null, 0, 20).totalElements());
        assertEquals(0, orders.search(routeKey, null, today().minusDays(1), 0, 20).totalElements());
        assertEquals(2, orders.search(routeKey, " ", null, 0, 20).totalElements());
        assertEquals(4, as(sender, () -> orders.findMine(0, 20)).totalElements());
    }

    @Test
    void equalDatesUseStablePagesAndMineContainsOnlyOwner() {
        User sender = createUser("+996700123456");
        User other = createUser("+996700654321");
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 3; i++) ids.add(create(sender, today()).id());
        ids.sort(Comparator.comparing(UUID::toString));
        for (int page = 0; page < 3; page++) {
            var result = orders.search(routeKey, null, today(), page, 1);
            assertEquals(3, result.totalElements());
            assertEquals(ids.get(page), result.items().get(0).id());
        }
        assertTrue(orders.search(routeKey, null, null, 3, 1).items().isEmpty());
        assertEquals(0, as(other, () -> orders.findMine(0, 20)).totalElements());
        var own = create(other, today());
        var history = as(other, () -> orders.findMine(0, 20));
        assertEquals(1, history.totalElements());
        assertEquals(own.id(), history.items().get(0).id());
    }

    @Test
    void onlyOwnerCancelsAndRepeatedCancellationDoesNotChangeTimestamp() {
        User sender = createUser("+996700123456");
        User other = createUser("+996700654321");
        var created = create(sender, today());
        expect(403, "forbidden", () -> as(other, () -> orders.cancel(created.id())));
        assertTrue(orders.findById(created.id()).active());
        var cancelled = as(sender, () -> orders.cancel(created.id()));
        assertEquals(ParcelOrderStatus.CANCELLED, cancelled.status());
        assertFalse(cancelled.active());
        var repeated = as(sender, () -> orders.cancel(created.id()));
        assertEquals(cancelled.updatedAt(), repeated.updatedAt());
        jdbc.update("update parcel_orders set delivery_date = ? where id = ?", today().minusDays(1), created.id());
        assertEquals(cancelled.updatedAt(), as(sender, () -> orders.cancel(created.id())).updatedAt());
        expect(403, "forbidden", () -> as(other, () -> orders.cancel(created.id())));
    }

    @Test
    void expiredOpenOrderIsReadOnlyAndMissingRecordReturns404() {
        User sender = createUser("+996700123456");
        var created = create(sender, today());
        jdbc.update("update parcel_orders set delivery_date = ? where id = ?", today().minusDays(1), created.id());
        var expired = orders.findById(created.id());
        assertEquals(ParcelOrderStatus.OPEN, expired.status());
        assertFalse(expired.active());
        expect(409, "publication_closed", () -> as(sender, () -> orders.cancel(created.id())));
        expect(404, "not_found", () -> orders.findById(UUID.randomUUID()));
        expect(404, "not_found", () -> as(sender, () -> orders.cancel(UUID.randomUUID())));
    }

    @Test
    void rejectsInvalidPaginationAndLongKeys() {
        expect(400, "invalid_request", () -> orders.search(null, null, null, -1, 20));
        expect(400, "invalid_request", () -> orders.search(null, null, null, 0, 0));
        expect(400, "invalid_request", () -> orders.search(null, null, null, 0, 51));
        expect(400, "invalid_request", () -> orders.search("x".repeat(101), null, null, 0, 20));
        expect(400, "invalid_request", () -> orders.search(null, "x".repeat(101), null, 0, 20));
        User sender = createUser("+996700123456");
        expect(400, "invalid_request", () -> as(sender, () -> orders.findMine(-1, 20)));
    }

    private ParcelOrderResponse create(User sender, LocalDate date) {
        return as(sender, () -> orders.create(request(date)));
    }

    private ParcelOrderCreateRequest request(LocalDate date) {
        return new ParcelOrderCreateRequest(
                new LocationRequest(" Бишкек ", new BigDecimal("42.8746"), new BigDecimal("74.5698"), routeKey, "Бишкек"),
                new LocationRequest("Каракол", new BigDecimal("42.4907"), new BigDecimal("78.3936"), routeKey + ":to", "Каракол"),
                "CLOTHES", " Коробка с одеждой ", new BigDecimal("3"),
                " 40 x 30 x 20 см ", date, new BigDecimal("300"));
    }

    @Test
    void httpFlowPersistsSearchesProtectsAndCancels() throws Exception {
        User sender = createUser("+996700123456");
        User other = createUser("+996700654321");
        String created = mvc.perform(post("/api/parcel-orders").with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(request(today()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sender.id").value(sender.getId().toString()))
                .andExpect(jsonPath("$.sender.phone").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(json.readTree(created).path("id").asString());
        mvc.perform(get("/api/parcel-orders/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weightKg").value("3.000"))
                .andExpect(jsonPath("$.sender.phone").doesNotExist())
                .andExpect(jsonPath("$.sender.email").doesNotExist())
                .andExpect(jsonPath("$.sender.password").doesNotExist());
        mvc.perform(get("/api/parcel-orders").param("fromLocalityKey", routeKey)
                        .param("toLocalityKey", routeKey + ":to").param("date", today().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.items[0].sender.phone").doesNotExist());
        mvc.perform(get("/api/my/parcel-orders").with(user(other.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(post("/api/parcel-orders/" + id + "/cancel").with(user(other.getEmail())).with(csrf()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("forbidden"));
        assertEquals("OPEN", jdbc.queryForObject("select status from parcel_orders where id = ?", String.class, id));
        mvc.perform(post("/api/parcel-orders/" + id + "/cancel").with(user(sender.getEmail())).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(get("/api/parcel-orders").param("fromLocalityKey", routeKey))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/my/parcel-orders").with(user(sender.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].status").value("CANCELLED"));
    }

    @Test
    void httpFailuresDoNotSaveAndValidRequestStillSucceeds() throws Exception {
        User noPhone = createUser(null);
        User sender = createUser("+996700123456");
        String valid = json.writeValueAsString(request(today()));
        mvc.perform(post("/api/parcel-orders").with(user(noPhone.getEmail())).with(csrf())
                        .contentType("application/json").content(valid))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("phone_required"));
        mvc.perform(post("/api/parcel-orders").with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(request(today().minusDays(1)))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.date").value("invalid"));
        var invalid = request(today());
        invalid = new ParcelOrderCreateRequest(invalid.from(), invalid.to(), invalid.category(), invalid.description(),
                BigDecimal.ZERO, invalid.dimensions(), invalid.date(), invalid.budget());
        mvc.perform(post("/api/parcel-orders").with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.weightKg").value("out_of_range"));
        mvc.perform(post("/api/parcel-orders").with(csrf()).contentType("application/json").content(valid))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/parcel-orders").with(user(sender.getEmail()))
                        .contentType("application/json").content(valid))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("csrf_invalid"));
        assertEquals(0, as(sender, () -> orders.findMine(0, 20)).totalElements());
        assertEquals(0, as(noPhone, () -> orders.findMine(0, 20)).totalElements());
        mvc.perform(post("/api/parcel-orders").with(user(sender.getEmail())).with(csrf())
                        .contentType("application/json").content(valid))
                .andExpect(status().isCreated());
        assertEquals(1, as(sender, () -> orders.findMine(0, 20)).totalElements());
        mvc.perform(get("/api/parcel-orders/" + UUID.randomUUID()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("not_found"));
    }

    @RepeatedTest(3)
    void simultaneousCancellationsReturnSameCommittedState() throws Exception {
        User sender = createUser("+996700123456");
        var created = create(sender, today().plusDays(1));
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<String> cancel = () -> {
            ready.countDown();
            assertTrue(start.await(10, TimeUnit.SECONDS));
            return mvc.perform(post("/api/parcel-orders/" + created.id() + "/cancel")
                            .with(user(sender.getEmail())).with(csrf()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.active").value(false))
                    .andReturn().getResponse().getContentAsString();
        };
        try {
            var first = pool.submit(cancel);
            var second = pool.submit(cancel);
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
        assertEquals(ParcelOrderStatus.CANCELLED, orders.findById(created.id()).status());
        assertEquals(1, as(sender, () -> orders.findMine(0, 20)).totalElements());
        assertEquals(0, orders.search(routeKey, null, null, 0, 20).totalElements());
    }

    @ParameterizedTest
    @CsvSource({"weight_kg,0", "budget,-0.01", "from_latitude,90.1", "to_longitude,180.1"})
    void databaseRejectsInvalidUpdatesAndPreservesRecord(String column, String value) {
        User sender = createUser("+996700123456");
        var created = create(sender, today());
        var before = orders.findById(created.id());
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update parcel_orders set " + column + " = ? where id = ?", new BigDecimal(value), created.id()));
        assertEquals(before, orders.findById(created.id()));
        assertNotNull(create(sender, today()).id());
        assertEquals(2, as(sender, () -> orders.findMine(0, 20)).totalElements());
    }

    @Test
    void acceptsMaximumAmountsLengthsAndAllCategories() throws Exception {
        User sender = createUser("+996700123456");
        for (String category : PARCEL_CATEGORIES) {
            var from = new LocationRequest("Юг", new BigDecimal("-90"), new BigDecimal("-180"), routeKey, "Юг");
            var to = new LocationRequest("Север", new BigDecimal("90"), new BigDecimal("180"), routeKey + ":to", "Север");
            var input = new ParcelOrderCreateRequest(from, to, category, "я".repeat(1000),
                    new BigDecimal("999999999.999"), "ы".repeat(200), today().plusDays(1),
                    new BigDecimal("9999999999.99"));
            String response = mvc.perform(post("/api/parcel-orders").with(user(sender.getEmail())).with(csrf())
                            .contentType("application/json").content(json.writeValueAsString(input)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.category").value(category))
                    .andExpect(jsonPath("$.weightKg").value("999999999.999"))
                    .andExpect(jsonPath("$.budget").value("9999999999.99"))
                    .andReturn().getResponse().getContentAsString();
            var loaded = orders.findById(UUID.fromString(json.readTree(response).path("id").asString()));
            assertEquals(input.description(), loaded.description());
            assertEquals(input.dimensions(), loaded.dimensions());
            assertEquals(input.category(), loaded.category());
        }
        assertEquals(PARCEL_CATEGORIES.size(), as(sender, () -> orders.findMine(0, 20)).totalElements());
    }

    private User createUser(String phone) {
        User user = new User();
        user.setName("Parcel sender");
        user.setEmail("parcel-order-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone(phone);
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        return user;
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Bishkek"));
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

    private static ApiException expect(int status, String code, Supplier<?> action) {
        ApiException error = assertThrows(ApiException.class, action::get);
        assertEquals(status, error.getStatus().value());
        assertEquals(code, error.getCode());
        return error;
    }
}
