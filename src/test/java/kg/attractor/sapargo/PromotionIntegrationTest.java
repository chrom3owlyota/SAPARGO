package kg.attractor.sapargo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.math.BigDecimal;
import kg.attractor.sapargo.service.impl.PromotionService;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql({"/db/reusable-demo-data.sql", "/db/mentor/free-transport-demo.sql"})
class PromotionIntegrationTest {
    private static final String OWNER = "driver1@demo.test";
    private static final String OTHER = "driver2@demo.test";
    private static final String ADMIN = "client2@demo.test";
    private static final String TRIP = "a4688b86-186e-5d79-8a2d-c6d153017bea";
    private static final String EARLIER = "ef6630bb-4f67-5f32-a1e5-3a76a5f0ebcc";
    private static final String LISTING = "/api/promotions/listings/TRIP/" + TRIP;
    private static final String MANAGE = "/api/admin/promotions/";
    private static final String EFFECTS = "/api/promotions/active?type=TRIP&ids=" + TRIP;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired PromotionService promotions;

    @BeforeEach
    void setDemoRoute() {
        // ON CONFLICT preserves old demo dates, so define availability and ordering here.
        jdbc.update("update promotion_tariffs set price=50");
        jdbc.update("insert into driver_balances(driver_id,amount) select id,1000 from users where email=? on conflict do nothing",OWNER);
        OffsetDateTime departure = OffsetDateTime.now().plusDays(7);
        jdbc.update("update trips set from_locality_key = 'demo:promotion-test', departure_at = ? where id = ?",
                departure, UUID.fromString(EARLIER));
        jdbc.update("update trips set from_locality_key = 'demo:promotion-test', departure_at = ? where id = ?",
                departure.plusDays(7), UUID.fromString(TRIP));
    }

    private ResultActions submit(String owner, String kind, int price) throws Exception {
        return mvc.perform(post(LISTING).with(user(owner)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"%s\",\"expectedPrice\":%d}".formatted(kind, price)));
    }

    private String field(ResultActions result, String name) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray()).get(name).asText();
    }

    private ResultActions manage(String id, String action) throws Exception {
        return mvc.perform(post(MANAGE + id + "/" + action).with(user(ADMIN).roles("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Проверка отключения\"}"));
    }

    private ResultActions pay(String id, String owner) throws Exception {
        return payment(id, owner, UUID.randomUUID(), "DIRECT_DEMO", "SUCCESS");
    }

    private ResultActions payment(String id, String owner, UUID key, String method, String outcome) throws Exception {
        return mvc.perform(post("/api/promotions/" + id + "/payments").with(user(owner)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"requestId\":\"%s\",\"method\":\"%s\",\"outcome\":\"%s\"}".formatted(key, method, outcome)));
    }
    private ResultActions promotion(String id) throws Exception {
        return mvc.perform(get(LISTING).with(user(OWNER)));
    }
    private String create() throws Exception { return field(submit(OWNER, "BOOST", 50).andExpect(status().isCreated()), "id"); }
    private BigDecimal balance() { return jdbc.queryForObject("select amount from driver_balances where driver_id = (select id from users where email = ?)", BigDecimal.class, OWNER); }
    private long count(String table, String id) { return jdbc.queryForObject("select count(*) from " + table + " where promotion_id = ?", Long.class, UUID.fromString(id)); }

    private void firstTrip(String id) throws Exception {
        mvc.perform(get("/api/trips?size=1&fromLocalityKey=demo:promotion-test")).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(id));
    }

    @Test
    void queueFiltersComputedStatusAndCountsMatchesBeforePagination() throws Exception {
        // The admin queue includes existing history, not only this test's requests.
        long existingBoosts = jdbc.queryForObject(
                "select count(*) from promotion_history where kind = 'BOOST'", Long.class);
        long existingExpired = jdbc.queryForObject(
                "select count(*) from promotion_history where kind = 'BOOST' and status = 'EXPIRED'", Long.class);
        long existingActive = jdbc.queryForObject(
                "select count(*) from promotion_history where kind = 'BOOST' and status = 'ACTIVE'", Long.class);

        String first = field(submit(OWNER, "BOOST", 50).andExpect(status().isCreated()), "id");
        pay(first, OWNER).andExpect(status().isOk());
        jdbc.update("update listing_promotions set starts_at = now() - interval '25 hours', ends_at = now() - interval '1 hour' where id = ?", UUID.fromString(first));
        String second = field(submit(OWNER, "BOOST", 50).andExpect(status().isCreated()), "id");
        String urgent = field(submit(OWNER, "URGENT", 50).andExpect(status().isCreated()), "id");

        // PostgreSQL now() is constant within this transaction. Give our rows distinct
        // timestamps after the existing history instead of ordering by random UUIDs.
        OffsetDateTime createdAt = jdbc.queryForObject(
                "select greatest(coalesce(max(created_at), now()), now()) + interval '1 second' from listing_promotions",
                OffsetDateTime.class);
        jdbc.update("update listing_promotions set created_at = ? where id = ?", createdAt, UUID.fromString(first));
        jdbc.update("update listing_promotions set created_at = ? where id = ?", createdAt.plusSeconds(1), UUID.fromString(second));
        jdbc.update("update listing_promotions set created_at = ? where id = ?", createdAt.plusSeconds(2), UUID.fromString(urgent));

        String queue = "/api/admin/promotions?kind=BOOST&size=1";
        mvc.perform(get(queue).with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(existingBoosts + 2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(second))
                .andExpect(jsonPath("$.items[0].status").value("AWAITING_PAYMENT"));
        mvc.perform(get(queue + "&page=1").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(existingBoosts + 2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(first))
                .andExpect(jsonPath("$.items[0].kind").value("BOOST"))
                .andExpect(jsonPath("$.items[0].status").value("EXPIRED"));
        mvc.perform(get(queue + "&status=EXPIRED").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(existingExpired + 1))
                .andExpect(jsonPath("$.items[0].id").value(first));
        ResultActions active = mvc.perform(get(queue + "&status=ACTIVE").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(existingActive));
        if (existingActive == 0) {
            active.andExpect(jsonPath("$.items").isEmpty());
        } else {
            active.andExpect(jsonPath("$.items.length()").value(1))
                    .andExpect(jsonPath("$.items[0].kind").value("BOOST"))
                    .andExpect(jsonPath("$.items[0].status").value("ACTIVE"));
        }
        mvc.perform(get(queue + "&status=AWAITING_ACTIVATION").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void boostMovesAcrossPagesAndExpiresWithoutLosingHistory() throws Exception {
        firstTrip(EARLIER);
        String id = field(submit(OWNER, "BOOST", 50).andExpect(status().isCreated()), "id");
        var active = pay(id, OWNER).andExpect(jsonPath("$.outcome").value("SUCCESS"));
        OffsetDateTime start = OffsetDateTime.parse(field(active, "startsAt"));
        String end = field(active, "endsAt");
        assertEquals(Duration.ofHours(24), Duration.between(start, OffsetDateTime.parse(end)));
        promotion(id).andExpect(jsonPath("$.requests[0].endsAt").value(end));
        mvc.perform(get(EFFECTS)).andExpect(jsonPath("$[0].kind").value("BOOST"));
        firstTrip(TRIP);
        jdbc.update("update listing_promotions set starts_at = now() - interval '25 hours', ends_at = now() - interval '1 hour' where id = ?", UUID.fromString(id));
        firstTrip(EARLIER);
        mvc.perform(get(EFFECTS)).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get(LISTING).with(user(OWNER))).andExpect(jsonPath("$.requests[0].status").value("EXPIRED"));
        submit(OWNER, "BOOST", 50).andExpect(status().isCreated());
    }

    @Test
    void checksOwnershipPermissionsAndQuotedPrice() throws Exception {
        submit(OTHER, "URGENT", 50).andExpect(status().isNotFound());
        mvc.perform(get(LISTING).with(user(OTHER))).andExpect(status().isNotFound());
        String id = field(submit(OWNER, "URGENT", 50).andExpect(status().isCreated()), "id");
        submit(OWNER, "URGENT", 50).andExpect(status().isConflict());
        pay(id, OTHER).andExpect(status().isNotFound());
        mvc.perform(post(MANAGE + id + "/activate").with(user(OWNER)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(put(MANAGE + "tariffs/URGENT").with(user(ADMIN).roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"price\":80}")).andExpect(status().isOk());
        pay(id, OWNER).andExpect(jsonPath("$.amount").value(50));
        firstTrip(EARLIER);
        manage(id, "disable").andExpect(jsonPath("$.status").value("DISABLED"));
        mvc.perform(get(EFFECTS)).andExpect(jsonPath("$").isEmpty());
        submit(OWNER, "URGENT", 50).andExpect(status().isConflict());
        submit(OWNER, "URGENT", 80).andExpect(jsonPath("$.price").value(80));
    }

    @Test
    void removalDisablesRequestsAndPreventsNewOnes() throws Exception {
        String id = field(submit(OWNER, "HIGHLIGHT", 50).andExpect(status().isCreated()), "id");
        pay(id, OWNER).andExpect(status().isOk());
        mvc.perform(post("/api/admin/listings/TRIP/" + TRIP + "/remove").with(user(ADMIN).roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Проверка модерации\"}")).andExpect(status().is2xxSuccessful());
        mvc.perform(get(EFFECTS)).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get(LISTING).with(user(OWNER))).andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.requests[0].status").value("DISABLED"));
        submit(OWNER, "URGENT", 50).andExpect(status().isConflict());
    }
    @Test void balancePaymentIsAtomicAndIdempotent() throws Exception {
        jdbc.update("update driver_balances set amount = 1000 where driver_id = (select id from users where email = ?)", OWNER);
        String id = create(); UUID key = UUID.randomUUID();
        var result = payment(id, OWNER, key, "BALANCE", "SUCCESS").andExpect(status().isOk()).andExpect(jsonPath("$.balanceAfter").value(950));
        String response = result.andReturn().getResponse().getContentAsString();
        payment(id, OWNER, key, "BALANCE", "SUCCESS").andExpect(content().json(response));
        payment(id, OWNER, key, "DIRECT_DEMO", "SUCCESS").andExpect(status().isConflict());
        payment(id, OWNER, UUID.randomUUID(), "DIRECT_DEMO", "SUCCESS").andExpect(status().isConflict());
        assertEquals(new BigDecimal("950.00"), balance()); assertEquals(1, count("balance_operations", id)); assertEquals(1, count("promotion_payments", id));
        jdbc.update("update trips set status = 'CANCELLED' where id = ?", UUID.fromString(TRIP));
        payment(id, OWNER, key, "BALANCE", "SUCCESS").andExpect(content().json(response));
    }
    @Test void insufficientFundsAndFailedSimulationLeaveNoDebitOrActivation() throws Exception {
        jdbc.update("update driver_balances set amount = 0 where driver_id = (select id from users where email = ?)", OWNER);
        String id = create();
        payment(id, OWNER, UUID.randomUUID(), "BALANCE", "SUCCESS").andExpect(status().isConflict());
        payment(id, OWNER, UUID.randomUUID(), "DIRECT_DEMO", "FAILED").andExpect(jsonPath("$.outcome").value("FAILED"));
        assertEquals(new BigDecimal("0.00"), balance()); assertEquals(0, count("balance_operations", id));
        promotion(id).andExpect(jsonPath("$.requests[0].status").value("AWAITING_PAYMENT"));
        pay(id, OWNER).andExpect(jsonPath("$.outcome").value("SUCCESS"));
        assertEquals(new BigDecimal("0.00"), balance());
    }
    @Test void closingAndReopeningNeverResumesTheEffect() throws Exception {
        String id = create(); pay(id, OWNER).andExpect(status().isOk());
        jdbc.update("update trips set status = 'CANCELLED' where id = ?", UUID.fromString(TRIP));
        jdbc.update("update trips set status = 'PUBLISHED' where id = ?", UUID.fromString(TRIP));
        promotion(id).andExpect(jsonPath("$.requests[0].status").value("DISABLED"))
                .andExpect(jsonPath("$.requests[0].terminationReason").value("LISTING_CLOSED"));
        mvc.perform(get(EFFECTS)).andExpect(jsonPath("$").isEmpty());
    }
    @Test void expirationIsPermanentEvenWhenListingIsExtendedBeforeTheScheduler() throws Exception {
        String id = create(); pay(id, OWNER).andExpect(status().isOk());
        jdbc.update("update trips set departure_at = now() - interval '1 minute' where id = ?", UUID.fromString(TRIP));
        jdbc.update("update trips set departure_at = now() + interval '7 days' where id = ?", UUID.fromString(TRIP));
        promotions.expire();
        promotion(id).andExpect(jsonPath("$.requests[0].status").value("DISABLED"));
        mvc.perform(get(EFFECTS)).andExpect(jsonPath("$").isEmpty());
    }
    @Test void clientDirectPaymentDoesNotCreateDriverBalance() throws Exception {
        String ride = "836e5db0-0ebf-5703-b17e-42fdf951e533"; String path = "/api/promotions/listings/RIDE_REQUEST/" + ride;
        jdbc.update("update ride_requests set departure_at = now() + interval '7 days' where id = ?", UUID.fromString(ride));
        String id = field(mvc.perform(post(path).with(user("client1@demo.test")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"kind\":\"URGENT\",\"expectedPrice\":50}")).andExpect(status().isCreated()), "id");
        payment(id, "client1@demo.test", UUID.randomUUID(), "BALANCE", "SUCCESS").andExpect(status().isForbidden());
        payment(id, "client1@demo.test", UUID.randomUUID(), "DIRECT_DEMO", "SUCCESS").andExpect(status().isOk());
        assertEquals(0, jdbc.queryForObject("select count(*) from driver_balances where driver_id = (select id from users where email = 'client1@demo.test')", Integer.class));
    }
    @Test void adminMustGiveReasonAndNewPurchasesHaveNoManualActivation() throws Exception {
        String id = create(); pay(id, OWNER).andExpect(status().isOk());
        mvc.perform(post(MANAGE + id + "/disable").with(user(ADMIN).roles("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(post(MANAGE + id + "/activate").with(user(ADMIN).roles("ADMIN")).with(csrf())).andExpect(status().isNotFound());
    }

    @Test void historyAndDetailsArePrivateAndAdminFilteringUsesFinalStatuses() throws Exception {
        String id=create();pay(id,OWNER).andExpect(status().isOk());
        mvc.perform(get("/api/promotions/"+id).with(user(OTHER))).andExpect(status().isNotFound());
        mvc.perform(get("/api/promotions/"+id+"/payments").with(user(OTHER))).andExpect(status().isNotFound());
        mvc.perform(get("/api/promotions/"+id+"/payments").with(user(OWNER))).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get(MANAGE+id).with(user(OWNER))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/promotions?kind=BOOST&status=ACTIVE&size=1").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].activationSource").value("SYSTEM"))
                .andExpect(jsonPath("$.items[0].activatedBy").doesNotExist());
    }

    @Test void insufficientBalanceRetryKeepsItsOriginalFailureEvenAfterTopUp() throws Exception {
        String id=create(); UUID key=UUID.randomUUID();
        jdbc.update("update driver_balances set amount=0 where driver_id=(select id from users where email=?)",OWNER);
        payment(id,OWNER,key,"BALANCE","SUCCESS").andExpect(status().isConflict());
        jdbc.update("update driver_balances set amount=1000 where driver_id=(select id from users where email=?)",OWNER);
        payment(id,OWNER,key,"BALANCE","SUCCESS").andExpect(status().isConflict());
        assertEquals(new BigDecimal("1000.00"),balance());assertEquals(0,count("balance_operations",id));
        mvc.perform(get("/api/promotions/"+id+"/payments").with(user(OWNER)))
                .andExpect(jsonPath("$.items[0].outcome").value("FAILED"));
        payment(id,OWNER,UUID.randomUUID(),"BALANCE","SUCCESS").andExpect(status().isOk());
    }

}
