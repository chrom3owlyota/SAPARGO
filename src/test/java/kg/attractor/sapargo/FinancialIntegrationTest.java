package kg.attractor.sapargo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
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
class FinancialIntegrationTest {
    private static final String DRIVER = "driver2@demo.test";
    private static final String CLIENT = "client1@demo.test";
    private static final String ADMIN = "client2@demo.test";
    private static final UUID DRIVER_ID = UUID.fromString("ff257abe-945f-59c9-ad46-a689176ba186");
    private static final String CARGO = "c57ec37d-ec0e-52c8-8b3f-3ecd75c35914";
    private static final String FREE = "6bd48276-4243-5a59-a01d-6ad63328a419";
    private static final String FREE_LISTING = "66be4358-982c-5e5f-bd50-ed09287438ac";
    private static final String BALANCE = "/api/admin/balances/" + DRIVER_ID;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    @BeforeEach
    void initialize() throws Exception {
        jdbc.update("delete from user_restrictions");
        jdbc.update("delete from commission_settings");
        jdbc.update("insert into user_roles(user_id,role_id) select u.id,r.id from users u cross join roles r where u.email=? and r.role_name='ADMIN' on conflict do nothing", ADMIN);
        setting("\"scope\":\"GENERAL\",\"enabled\":true,\"percent\":10");
    }

    @Test
    void agreedCargoPriceDebtRepaymentAndCorrectionReconcileWithStatistics() throws Exception {
        var before = statistics();
        Departures.cargo(jdbc, CARGO);
        // The accepted offer is 2800; the customer's original budget is 3000.
        postAs(DRIVER, "/api/cargo-requests/" + CARGO + "/complete", null).andExpect(status().isOk());
        postAs(DRIVER, "/api/cargo-requests/" + CARGO + "/complete", null).andExpect(status().isOk());
        var operation = commission("CARGO", CARGO);
        assertEquals(new BigDecimal("2800.00"), operation.get("order_amount"));
        assertEquals(new BigDecimal("-280.00"), operation.get("amount"));
        assertEquals("ORDER_COMPLETED", operation.get("reason"));
        assertNotNull(operation.get("created_at"));
        assertEquals("/details.html?type=cargo&id=" + CARGO, operation.get("order_link"));
        balance("-280.00", true);
        var charged = statistics();
        assertDelta(before, charged, "completed", "1");
        assertDelta(before, charged, "turnover", "2800");
        assertDelta(before, charged, "commissions", "280");

        String quote = "/api/parcel-requests/b3893085-6573-51d3-a45c-3098a7fa77fa/quote";
        // Quote a future, published trip so publication expiry cannot mask the debt check.
        jdbc.update("update trips set status='PUBLISHED',removed_at=null,departure_at=? where id=(select trip_id from parcel_requests where id=?::uuid)",
                OffsetDateTime.now().plusDays(7), "b3893085-6573-51d3-a45c-3098a7fa77fa");
        jdbc.update("update parcel_requests set status='WAITING_PRICE',price=null where id='b3893085-6573-51d3-a45c-3098a7fa77fa'");
        postAs(DRIVER, quote, "{\"price\":100}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("driver_balance_negative"));
        // Reused demo rows retain their original dates because the seed uses ON CONFLICT DO NOTHING.
        jdbc.update("update trips set departure_at = ? where id = ?::uuid",
                OffsetDateTime.now().plusDays(7), "a4688b86-186e-5d79-8a2d-c6d153017bea");
        postAs(DRIVER, "/api/trips/a4688b86-186e-5d79-8a2d-c6d153017bea/passenger-requests", null)
                .andExpect(status().isCreated());

        String topUp = "{\"amount\":280,\"reason\":\"Погашение долга\",\"requestId\":\"" + UUID.randomUUID() + "\"}";
        postAs(DRIVER, BALANCE + "/top-ups", topUp).andExpect(status().isForbidden());
        postAs(CLIENT, BALANCE + "/top-ups", topUp).andExpect(status().isForbidden());
        adminPost(BALANCE + "/top-ups", topUp).andExpect(status().isCreated());
        adminPost(BALANCE + "/top-ups", topUp).andExpect(status().isOk());
        balance("0.00", false);
        postAs(DRIVER, quote, "{\"price\":100}").andExpect(status().isOk());

        String adjustment = "{\"amount\":5,\"reason\":\"Корректировка начисления\",\"requestId\":\"" + UUID.randomUUID()
                + "\",\"correctsOperationId\":\"" + operation.get("id") + "\"}";
        adminPost(BALANCE + "/adjustments", adjustment).andExpect(status().isCreated());
        adminPost(BALANCE + "/adjustments", adjustment).andExpect(status().isOk());
        balance("5.00", false);
        assertEquals(3, jdbc.queryForObject("select count(*) from balance_operations where driver_id=?", Integer.class, DRIVER_ID));
        assertEquals(new BigDecimal("5.00"), jdbc.queryForObject("select sum(amount) from balance_operations where driver_id=?", BigDecimal.class, DRIVER_ID));
        assertEquals(operation, jdbc.queryForMap("select * from balance_operations where id=?", operation.get("id")));
        var after = statistics();
        for (String key : new String[]{"completed", "turnover", "commissions"}) {
            assertEquals(charged.get(key), after.get(key), key);
        }
        assertEquals(new BigDecimal("280.00"), jdbc.queryForObject("select sum(amount) from balance_operations where driver_id=? and type='TOP_UP'", BigDecimal.class, DRIVER_ID));
    }

    @ParameterizedTest
    @CsvSource({"true, 5, 5, VEHICLE, true", "true, 0, 0, VEHICLE, true", "false, 5, 0, VEHICLE, false"})
    void vehicleOverrideControlsTheActualChargeEvenWhenZeroOrDisabled(boolean enabled, int rate,
                                                                      int appliedRate, String scope,
                                                                      boolean appliedEnabled) throws Exception {
        setting("\"scope\":\"SERVICE\",\"serviceType\":\"FREE_TRANSPORT\",\"enabled\":true,\"percent\":7");
        setting("\"scope\":\"VEHICLE\",\"vehicleType\":\"PORTER\",\"enabled\":" + enabled
                + (enabled ? ",\"percent\":" + rate : ""));
        jdbc.update("update free_transports set price_unit='PER_HOUR',price=800 where id=?::uuid", FREE_LISTING);
        var before = statistics();
        Departures.reach(jdbc);
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", "{\"totalPrice\":2400}")
                .andExpect(status().isOk());
        var operation = commission("FREE_TRANSPORT", FREE);
        assertEquals(new BigDecimal("2400.00"), operation.get("order_amount"));
        assertEquals(BigDecimal.valueOf(appliedRate).setScale(2), operation.get("commission_percent"));
        assertEquals(appliedEnabled, operation.get("commission_enabled"));
        assertEquals(scope, operation.get("commission_scope"));
        BigDecimal fee = BigDecimal.valueOf(24L * appliedRate).setScale(2);
        balance(fee.negate().toPlainString(), fee.signum() > 0);
        assertDelta(before, statistics(), "turnover", "2400");
        assertDelta(before, statistics(), "commissions", fee.toPlainString());
    }

    @Test
    void serviceOverrideUsesFinalTotalAndKeepsItsSnapshotOnRetry() throws Exception {
        setting("\"scope\":\"SERVICE\",\"serviceType\":\"FREE_TRANSPORT\",\"enabled\":true,\"percent\":3");
        jdbc.update("update free_transports set price_unit='NEGOTIABLE',price=null where id=?::uuid", FREE_LISTING);
        var before = statistics();
        Departures.reach(jdbc);
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", "{\"totalPrice\":11.00}")
                .andExpect(status().isOk());
        var operation = commission("FREE_TRANSPORT", FREE);
        assertEquals("SERVICE", operation.get("commission_scope"));
        assertEquals(new BigDecimal("-0.33"), operation.get("amount"));
        setting("\"scope\":\"SERVICE\",\"serviceType\":\"FREE_TRANSPORT\",\"enabled\":true,\"percent\":90");
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", "{\"totalPrice\":999}")
                .andExpect(status().isOk());
        assertEquals(operation, commission("FREE_TRANSPORT", FREE));
        balance("-0.33", true);
        assertDelta(before, statistics(), "turnover", "11.00");
        assertDelta(before, statistics(), "commissions", "0.33");
    }

    @Test
    void newVehicleCategoryChargesItsRateFromAgreedPriceAndKeepsHistory() throws Exception {
        setting("\"scope\":\"SERVICE\",\"serviceType\":\"CARGO\",\"enabled\":true,\"percent\":7");
        setting("\"scope\":\"VEHICLE\",\"vehicleType\":\"SEMI_TRUCK\",\"enabled\":true,\"percent\":2");
        jdbc.update("update cargo_offers set price = 2000 where cargo_request_id = ?::uuid and status = 'ACCEPTED'", CARGO);
        jdbc.update("update vehicles set vehicle_type = 'SEMI_TRUCK' where owner_id = ?", DRIVER_ID);
        Departures.cargo(jdbc, CARGO);
        postAs(DRIVER, "/api/cargo-requests/" + CARGO + "/complete", null).andExpect(status().isOk());
        var operation = commission("CARGO", CARGO);
        assertEquals(new BigDecimal("2000.00"), operation.get("order_amount"));
        assertEquals(new BigDecimal("-40.00"), operation.get("amount"));
        assertEquals(new BigDecimal("2.00"), operation.get("commission_percent"));
        assertEquals("VEHICLE", operation.get("commission_scope"));

        setting("\"scope\":\"VEHICLE\",\"vehicleType\":\"SEMI_TRUCK\",\"enabled\":true,\"percent\":5");
        calculate("SEMI_TRUCK", null, "2000.00").andExpect(jsonPath("$.commission").value(100.0))
                .andExpect(jsonPath("$.appliedScope").value("VEHICLE"));
        assertEquals(operation, commission("CARGO", CARGO));
        mvc.perform(get("/api/balance/operations").with(user(DRIVER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].amount").value(-40.0))
                .andExpect(jsonPath("$.items[0].commissionPercent").value(2.0));
    }

    @Test
    void serviceCategoryRuleSitsBetweenVehicleAndServiceType() throws Exception {
        setting("\"scope\":\"SERVICE\",\"serviceType\":\"CARGO\",\"enabled\":true,\"percent\":7");
        setting("\"scope\":\"SERVICE\",\"serviceCategory\":\"MOVING\",\"enabled\":true,\"percent\":4");
        calculate("PORTER", "MOVING", "2000.00").andExpect(jsonPath("$.commission").value(80.0))
                .andExpect(jsonPath("$.appliedScope").value("SERVICE"));
        calculate("PORTER", "COMMERCIAL_CARGO", "2000.00").andExpect(jsonPath("$.commission").value(140.0));
        setting("\"scope\":\"VEHICLE\",\"vehicleType\":\"PORTER\",\"enabled\":true,\"percent\":1");
        calculate("PORTER", "MOVING", "2000.00").andExpect(jsonPath("$.commission").value(20.0))
                .andExpect(jsonPath("$.appliedScope").value("VEHICLE"));
        jdbc.update("delete from commission_settings where scope = 'VEHICLE'");
        setting("\"scope\":\"SERVICE\",\"serviceCategory\":\"MOVING\",\"enabled\":true,\"percent\":0");
        calculate("PORTER", "MOVING", "2000.00").andExpect(jsonPath("$.commission").value(0.0))
                .andExpect(jsonPath("$.enabled").value(true));
        setting("\"scope\":\"SERVICE\",\"serviceCategory\":\"MOVING\",\"enabled\":false");
        calculate("PORTER", "MOVING", "2000.00").andExpect(jsonPath("$.commission").value(0.0))
                .andExpect(jsonPath("$.enabled").value(false));
        mvc.perform(put("/api/admin/commissions").with(user(ADMIN).roles("ADMIN")).with(csrf())
                        .contentType("application/json")
                        .content("{\"scope\":\"SERVICE\",\"serviceType\":\"CARGO\",\"serviceCategory\":\"MOVING\",\"enabled\":true,\"percent\":1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/commissions").with(user(ADMIN).roles("ADMIN")).with(csrf())
                        .contentType("application/json")
                        .content("{\"scope\":\"SERVICE\",\"serviceCategory\":\"UNKNOWN\",\"enabled\":true,\"percent\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.serviceCategory").value("invalid"));

        jdbc.update("delete from commission_settings where service_category = 'MOVING'");
        jdbc.update("update cargo_requests set service_category = 'MOVING' where id = ?::uuid", CARGO);
        jdbc.update("update cargo_offers set price = 2000 where cargo_request_id = ?::uuid and status = 'ACCEPTED'", CARGO);
        setting("\"scope\":\"SERVICE\",\"serviceCategory\":\"MOVING\",\"enabled\":true,\"percent\":3");
        Departures.cargo(jdbc, CARGO);
        postAs(DRIVER, "/api/cargo-requests/" + CARGO + "/complete", null).andExpect(status().isOk());
        assertEquals(new BigDecimal("-60.00"), commission("CARGO", CARGO).get("amount"));
    }

    private ResultActions calculate(String vehicleType, String serviceCategory, String amount) throws Exception {
        var request = get("/api/admin/commissions/calculate").with(user(ADMIN).roles("ADMIN"))
                .param("serviceType", "CARGO").param("vehicleType", vehicleType).param("amount", amount);
        if (serviceCategory != null) request.param("serviceCategory", serviceCategory);
        return mvc.perform(request).andExpect(status().isOk());
    }

    @Test
    void pendingAndUnauthorizedCompletionCannotChangeMoneyOrStatistics() throws Exception {
        var before = statistics();
        var operationsBefore = jdbc.queryForList("select * from balance_operations order by id");
        String pending = "/api/free-transport-requests/d90b0520-1389-5bb6-8976-b9e165064c9c/complete";
        postAs("driver1@demo.test", pending, null).andExpect(status().isConflict());
        postAs(CLIENT, "/api/free-transport-requests/" + FREE + "/complete", null).andExpect(status().isForbidden());
        postAs("driver1@demo.test", "/api/free-transport-requests/" + FREE + "/complete", null).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/statistics").with(user(DRIVER))).andExpect(status().isForbidden());
        assertEquals(operationsBefore, jdbc.queryForList("select * from balance_operations order by id"));
        balance("0.00", false);
        assertEquals(before, statistics());
    }

    private void setting(String fields) throws Exception {
        mvc.perform(put("/api/admin/commissions").with(user(ADMIN).roles("ADMIN")).with(csrf())
                .contentType("application/json").content("{" + fields + "}")).andExpect(status().isOk());
    }

    private Map<String, Object> commission(String type, String orderId) {
        return jdbc.queryForMap(
                "select * from balance_operations where driver_id = ? and type = 'COMMISSION' and order_type = ? and order_id = ?",
                DRIVER_ID, type, UUID.fromString(orderId));
    }

    private ResultActions postAs(String email, String path, String body) throws Exception {
        var request = post(path).with(user(email)).with(csrf());
        if (body != null) request.contentType("application/json").content(body);
        return mvc.perform(request);
    }

    private ResultActions adminPost(String path, String body) throws Exception {
        return mvc.perform(post(path).with(user(ADMIN).roles("ADMIN")).with(csrf()).contentType("application/json").content(body));
    }

    private JsonNode statistics() throws Exception {
        return json.readTree(mvc.perform(get("/api/admin/statistics").param("period", "all")
                .with(user(ADMIN).roles("ADMIN"))).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).get("metrics");
    }

    private void balance(String amount, boolean restricted) throws Exception {
        var body = json.readTree(mvc.perform(get("/api/balance").with(user(DRIVER))).andExpect(status().isOk())
                .andExpect(jsonPath("$.restricted").value(restricted)).andReturn().getResponse().getContentAsByteArray());
        assertEquals(0, new BigDecimal(amount).compareTo(new BigDecimal(body.get("amount").asText())));
    }

    private void assertDelta(JsonNode before, JsonNode after, String key, String expected) {
        BigDecimal delta = new BigDecimal(after.get(key).asText()).subtract(new BigDecimal(before.get(key).asText()));
        assertEquals(0, new BigDecimal(expected).compareTo(delta), key);
    }
}
