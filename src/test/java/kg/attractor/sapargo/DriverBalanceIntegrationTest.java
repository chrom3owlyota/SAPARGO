package kg.attractor.sapargo;

import jakarta.persistence.EntityManager;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql({"/db/reusable-demo-data.sql", "/db/mentor/free-transport-demo.sql", "/db/complaints-accepted-orders.sql",
        "/db/unrelated-balance-operations.sql"})
class DriverBalanceIntegrationTest {
    private static final String DRIVER = "driver2@demo.test";
    private static final UUID DRIVER_ID = UUID.fromString("ff257abe-945f-59c9-ad46-a689176ba186");
    private static final String OTHER = "driver1@demo.test";
    private static final String CLIENT = "client1@demo.test";
    private static final String ADMIN = "client2@demo.test";
    private static final String TRIP = "a5de4d25-3b67-5e98-868b-d72ea4cd3f69";
    private static final String CARGO = "c57ec37d-ec0e-52c8-8b3f-3ecd75c35914";
    private static final String ANIMALS = "caa86e97-0d3d-5c7f-844e-2412fd6d6564";
    private static final String PARCEL = "dfcbc8cd-b77e-5306-840f-f758cc9166ab";
    private static final String RIDE = "836e5db0-0ebf-5703-b17e-42fdf951e533";
    private static final String FREE = "6bd48276-4243-5a59-a01d-6ad63328a419";
    private static final UUID FREE_LISTING = UUID.fromString("66be4358-982c-5e5f-bd50-ed09287438ac");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired EntityManager entities;
    @Autowired UserService users;

    @BeforeEach
    void initialize() throws Exception {
        jdbc.update("delete from user_restrictions");
        jdbc.update("delete from commission_settings");
        jdbc.update("insert into user_roles(user_id,role_id) select u.id,r.id from users u cross join roles r where u.email = ? and r.role_name = 'ADMIN' on conflict do nothing", ADMIN);
        setting("{\"scope\":\"GENERAL\",\"enabled\":true,\"percent\":10}");
    }

    @Test
    void initializesExistingAndNewDriversWithoutChargingOldOrders() throws Exception {
        balance(0);
        var operationsBefore = jdbc.queryForList("select * from balance_operations order by id");
        Departures.reach(jdbc);
        postAs(OTHER, "/api/free-transport-requests/5f31be90-cb5e-5f80-94ea-82aef2f17313/complete", null)
                .andExpect(status().isOk());
        assertEquals(operationsBefore, jdbc.queryForList("select * from balance_operations order by id"));
        var driver = users.create("Driver", "balance-" + UUID.randomUUID() + "@test.local", "unused",
                "+996700000001", Language.RU, RoleName.DRIVER);
        assertEquals(new BigDecimal("0.00"), jdbc.queryForObject(
                "select amount from driver_balances where driver_id = ?", BigDecimal.class, driver.getId()));
        users.save(driver);
        assertEquals(1, jdbc.queryForObject("select count(*) from driver_balances where driver_id = ?",
                Integer.class, driver.getId()));
    }

    @Test
    void completesAllSevenOrderTypesOnceAndKeepsAcceptedOrdersAvailableInDebt() throws Exception {
        List<String> paths = List.of("/api/trips/" + TRIP, "/api/cargo-requests/" + CARGO,
                "/api/animal-requests/" + ANIMALS, "/api/parcel-orders/" + PARCEL,
                "/api/ride-requests/" + RIDE, "/api/free-transport-requests/" + FREE);
        Departures.reach(jdbc);
        for (String path : paths) {
            postAs(DRIVER, path + "/complete", null).andExpect(status().isOk());
            postAs(DRIVER, path + "/complete", null).andExpect(status().isOk());
        }
        assertEquals(7, count());
        balance(-830);
        assertEquals(Set.of("PASSENGER", "PARCEL", "CARGO", "ANIMALS", "PARCEL_ORDER", "RIDE", "FREE_TRANSPORT"),
                new HashSet<>(jdbc.queryForList(
                        "select order_type from balance_operations where driver_id = ? and type = 'COMMISSION'",
                        String.class, DRIVER_ID)));
        entities.clear();
        mvc.perform(get("/api/balance/operations").with(user(DRIVER)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(7));
    }

    @Test
    void passengerGroupUsesTheTotalForAllSeats() throws Exception {
        jdbc.update("update ride_requests set passengers = 3 where id = ?", UUID.fromString(RIDE));
        Departures.reach(jdbc);
        postAs(DRIVER, "/api/ride-requests/" + RIDE + "/complete", null).andExpect(status().isOk());
        balance(-210);
        assertEquals(new BigDecimal("2100.00"), commission("RIDE", RIDE).get("order_amount"));
    }

    @Test
    void cancelledAndPendingOrdersNeverCharge() throws Exception {
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/cancel", null).andExpect(status().isOk());
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", null).andExpect(status().isConflict());
        assertEquals(0, count());
        balance(0);
    }

    @Test
    void zeroAndDisabledSettingsProduceZeroOperations() throws Exception {
        setting("{\"scope\":\"GENERAL\",\"enabled\":true,\"percent\":0}");
        Departures.reach(jdbc);
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", null).andExpect(status().isOk());
        setting("{\"scope\":\"GENERAL\",\"enabled\":false}");
        postAs(DRIVER, "/api/cargo-requests/" + CARGO + "/complete", null).andExpect(status().isOk());
        balance(0);
        assertEquals(2, count());
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from balance_operations where driver_id = ? and type = 'COMMISSION' and commission_enabled = false",
                Integer.class, DRIVER_ID));
    }

    @Test
    void roundsHalfUpAndNeverRepricesExistingOperations() throws Exception {
        setting("{\"scope\":\"GENERAL\",\"enabled\":true,\"percent\":3}");
        jdbc.update("update free_transports set price = 0.50 where id = ?", FREE_LISTING);
        Departures.reach(jdbc);
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", null).andExpect(status().isOk());
        balance(-0.02);
        setting("{\"scope\":\"GENERAL\",\"enabled\":true,\"percent\":90}");
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", null).andExpect(status().isOk());
        balance(-0.02);
        assertEquals(new BigDecimal("3.00"), commission("FREE_TRANSPORT", FREE).get("commission_percent"));
    }

    @Test
    void snapshotsVehicleSettingAndPreventsHourlyRateBeingChargedAsATotal() throws Exception {
        setting("{\"scope\":\"VEHICLE\",\"vehicleType\":\"PORTER\",\"enabled\":true,\"percent\":5}");
        jdbc.update("update free_transports set price_unit = 'PER_HOUR', price = 800 where id = ?", FREE_LISTING);
        Departures.reach(jdbc);
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", "{\"totalPrice\":2400}")
                .andExpect(status().isOk());
        balance(-120);
        var operation = commission("FREE_TRANSPORT", FREE);
        assertEquals(new BigDecimal("2400.00"), operation.get("order_amount"));
        assertEquals("VEHICLE", operation.get("commission_scope"));
    }

    @Test
    void missingHourlyTotalLeavesOrderAndBalanceUnchanged() throws Exception {
        jdbc.update("update free_transports set price_unit = 'PER_HOUR' where id = ?", FREE_LISTING);
        Departures.reach(jdbc);
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("order_total_required"));
        assertEquals("ACCEPTED", jdbc.queryForObject("select status from free_transport_requests where id = ?",
                String.class, UUID.fromString(FREE)));
        assertEquals(0, count());
        balance(0);
    }

    @Test
    void rejectsInvalidTotalAndCannotOverrideFixedPrice() throws Exception {
        Departures.reach(jdbc);
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", "{\"totalPrice\":-1}")
                .andExpect(status().isBadRequest());
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", "{\"totalPrice\":1.001}")
                .andExpect(status().isBadRequest());
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", "{\"totalPrice\":0}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.totalPrice").exists());
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", "{\"totalPrice\":1}")
                .andExpect(status().isOk());
        balance(-280);
    }

    @Test
    void historyIsPrivatePaginatedAndCannotBeChangedThroughApi() throws Exception {
        Departures.reach(jdbc);
        postAs(DRIVER, "/api/trips/" + TRIP + "/complete", null).andExpect(status().isOk());
        var first = mvc.perform(get("/api/balance/operations?size=1").with(user(DRIVER)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(2)).andReturn().getResponse();
        String id = json.readTree(first.getContentAsByteArray()).get("items").get(0).get("id").asText();
        mvc.perform(get("/api/balance/operations/" + id).with(user(DRIVER))).andExpect(status().isOk());
        mvc.perform(get("/api/balance/operations/" + id).with(user(OTHER))).andExpect(status().isNotFound());
        mvc.perform(get("/api/balance").with(user(CLIENT))).andExpect(status().isForbidden());
        mvc.perform(get("/api/balance")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/balance/operations?page=-1").with(user(DRIVER))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/balance/operations?size=101").with(user(DRIVER))).andExpect(status().isBadRequest());
        postAs(DRIVER, "/api/balance", "{\"amount\":99999}").andExpect(status().isMethodNotAllowed());
        balance(-90);
    }

    @Test
    void rejectsStaleOffersAfterDriverGoesIntoDebtButAllowsClientRequests() throws Exception {
        balance(0);
        jdbc.update("update driver_balances set amount = -1 where driver_id = ?", DRIVER_ID);
        // Reused demo rows may have expired; this scenario needs an open, future publication.
        OffsetDateTime departure = OffsetDateTime.now().plusDays(7);
        jdbc.update("update cargo_requests set status = 'OPEN', departure_at = ? where id = ?",
                departure, UUID.fromString(CARGO));
        jdbc.update("update cargo_offers set status = 'PENDING' where id = ?", UUID.fromString("14d60d2f-95cd-5bbc-b0be-9184822632c2"));
        postAs(CLIENT, "/api/cargo-offers/14d60d2f-95cd-5bbc-b0be-9184822632c2/accept", null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("driver_balance_negative"));
        jdbc.update("update trips set departure_at = ? where id = ?", departure,
                UUID.fromString("a4688b86-186e-5d79-8a2d-c6d153017bea"));
        postAs(DRIVER, "/api/trips/a4688b86-186e-5d79-8a2d-c6d153017bea/passenger-requests", null)
                .andExpect(status().isCreated());
    }

    @Test
    void rejectsNewDriverActionsAndRestoresAccessAtZero() throws Exception {
        balance(0);
        // The balance check requires a publication that is still open, even when
        // these demo rows already exist with an old departure date in the test DB.
        jdbc.update("update trips set status = 'PUBLISHED', removed_at = null, departure_at = ? where id = ?",
                OffsetDateTime.now().plusDays(7), UUID.fromString(TRIP));
        jdbc.update("update driver_balances set amount = -1 where driver_id = ?", DRIVER_ID);
        jdbc.update("update parcel_requests set status = 'WAITING_PRICE', price = null where id = ?",
                UUID.fromString("b3893085-6573-51d3-a45c-3098a7fa77fa"));
        postAs(DRIVER, "/api/parcel-requests/b3893085-6573-51d3-a45c-3098a7fa77fa/quote", "{\"price\":100}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("driver_balance_negative"));
        jdbc.update("update driver_balances set amount = 0 where driver_id = ?", DRIVER_ID);
        jdbc.update("insert into balance_operations(driver_id,type,amount,balance_after,reason) values (?, 'TOP_UP',1,0,'Test top-up')", DRIVER_ID);
        postAs(DRIVER, "/api/parcel-requests/b3893085-6573-51d3-a45c-3098a7fa77fa/quote", "{\"price\":100}")
                .andExpect(status().isOk());
        balance(0);
    }

    private void setting(String body) throws Exception {
        mvc.perform(put("/api/admin/commissions").with(user(ADMIN).roles("ADMIN")).with(csrf())
                .contentType("application/json").content(body)).andExpect(status().isOk());
    }

    private ResultActions postAs(String email, String path, String body) throws Exception {
        var request = post(path).with(user(email)).with(csrf());
        if (body != null) request.contentType("application/json").content(body);
        return mvc.perform(request);
    }

    private void balance(double amount) throws Exception {
        mvc.perform(get("/api/balance").with(user(DRIVER))).andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(amount)).andExpect(jsonPath("$.restricted").value(amount < 0));
    }

    private int count() {
        return jdbc.queryForObject(
                "select count(*) from balance_operations where driver_id = ? and type = 'COMMISSION'",
                Integer.class, DRIVER_ID);
    }

    private Map<String, Object> commission(String type, String orderId) {
        return jdbc.queryForMap(
                "select * from balance_operations where driver_id = ? and type = 'COMMISSION' and order_type = ? and order_id = ?",
                DRIVER_ID, type, UUID.fromString(orderId));
    }
}
