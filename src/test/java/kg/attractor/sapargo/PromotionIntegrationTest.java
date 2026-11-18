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

    @BeforeEach
    void setDemoRoute() {
        // ON CONFLICT preserves old demo dates, so define availability and ordering here.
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
        return mvc.perform(post(MANAGE + id + "/" + action).with(user(ADMIN).roles("ADMIN")).with(csrf()));
    }

    private ResultActions pay(String id, String owner) throws Exception {
        return mvc.perform(post("/api/promotions/" + id + "/demo-payment").with(user(owner)).with(csrf()));
    }

    private void firstTrip(String id) throws Exception {
        mvc.perform(get("/api/trips?size=1&fromLocalityKey=demo:promotion-test")).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(id));
    }

    @Test
    void queueFiltersComputedStatusAndCountsMatchesBeforePagination() throws Exception {
        String first = field(submit(OWNER, "BOOST", 50).andExpect(status().isCreated()), "id");
        pay(first, OWNER).andExpect(status().isOk());
        manage(first, "activate").andExpect(status().isOk());
        jdbc.update("update listing_promotions set starts_at = now() - interval '25 hours', ends_at = now() - interval '1 hour' where id = ?", UUID.fromString(first));
        submit(OWNER, "BOOST", 50).andExpect(status().isCreated());
        submit(OWNER, "URGENT", 50).andExpect(status().isCreated());
        String queue = "/api/admin/promotions?kind=BOOST&size=1";
        mvc.perform(get(queue + "&page=1").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].kind").value("BOOST"));
        mvc.perform(get(queue + "&status=EXPIRED").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(first));
        mvc.perform(get(queue + "&status=ACTIVE").with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void boostMovesAcrossPagesAndExpiresWithoutLosingHistory() throws Exception {
        firstTrip(EARLIER);
        String id = field(submit(OWNER, "BOOST", 50).andExpect(status().isCreated()), "id");
        manage(id, "activate").andExpect(status().isConflict());
        pay(id, OWNER).andExpect(jsonPath("$.status").value("AWAITING_ACTIVATION"));
        firstTrip(EARLIER);
        mvc.perform(get(EFFECTS)).andExpect(jsonPath("$").isEmpty());
        var active = manage(id, "activate").andExpect(jsonPath("$.status").value("ACTIVE"));
        OffsetDateTime start = OffsetDateTime.parse(field(active, "startsAt"));
        String end = field(active, "endsAt");
        assertEquals(Duration.ofHours(24), Duration.between(start, OffsetDateTime.parse(end)));
        manage(id, "activate").andExpect(jsonPath("$.endsAt").value(end));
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
        pay(id, OWNER).andExpect(jsonPath("$.price").value(50));
        manage(id, "activate").andExpect(status().isOk());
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
        manage(id, "activate").andExpect(status().isOk());
        mvc.perform(post("/api/admin/listings/TRIP/" + TRIP + "/remove").with(user(ADMIN).roles("ADMIN")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Проверка модерации\"}")).andExpect(status().is2xxSuccessful());
        mvc.perform(get(EFFECTS)).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get(LISTING).with(user(OWNER))).andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.requests[0].status").value("DISABLED"));
        submit(OWNER, "URGENT", 50).andExpect(status().isConflict());
        manage(id, "activate").andExpect(status().isConflict());
    }
}
