package kg.attractor.sapargo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql({"/db/reusable-demo-data.sql", "/db/mentor/free-transport-demo.sql", "/db/complaints-accepted-orders.sql"})
class PublicIdIntegrationTest {
    private static final List<String> TABLES = List.of("trips", "passenger_requests", "parcel_requests",
            "cargo_requests", "parcel_orders", "ride_requests", "free_transports", "free_transport_requests");
    private static final String DRIVER = "driver2@demo.test";
    private static final String CLIENT = "client1@demo.test";
    private static final String ADMIN = "client2@demo.test";
    private static final String PASSENGER = "9a53207c-100e-5684-9643-d84ca34114fb";
    private static final String TRIP = "a5de4d25-3b67-5e98-868b-d72ea4cd3f69";
    private static final String FREE = "6bd48276-4243-5a59-a01d-6ad63328a419";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;

    @BeforeEach
    void initialize() {
        jdbc.update("delete from user_restrictions");
    }

    @Test
    void everyPublicationAndRequestHasItsOwnGloballyUniqueId() {
        var seen = new HashSet<String>();
        for (String table : TABLES) {
            var rows = jdbc.queryForList("select id,public_id from " + table);
            assertFalse(rows.isEmpty(), table);
            for (var row : rows) {
                String publicId = (String) row.get("public_id");
                assertNotNull(publicId, table);
                assertTrue(publicId.matches("SGO[A-Z0-9]{8}"), publicId);
                assertTrue(seen.add(publicId), publicId);
                assertEquals(publicId, jdbc.queryForObject("select public_id from public_ids where entity_table=? and entity_id=?",
                        String.class, table, row.get("id")));
            }
        }
        assertNotEquals(publicId("trips", TRIP), publicId("passenger_requests", PASSENGER));
    }

    @Test
    void apiCreationReturnsGeneratedIdAndWithdrawalKeepsIt() throws Exception {
        OffsetDateTime from = OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(1).withSecond(0).withNano(0);
        String request = """
                {"mode":"AREA","area":{"label":"Бишкек","latitude":42.87,"longitude":74.59,
                 "localityKey":"kg:bishkek","localityName":"Бишкек"},
                 "availableFrom":"%s","availableUntil":"%s",
                 "conditions":"Мебель","priceUnit":"PER_HOUR","price":"100.00"}
                """.formatted(from, from.plusDays(1));
        JsonNode created = json.readTree(mvc.perform(post("/api/free-transports").with(user(DRIVER)).with(csrf())
                        .contentType("application/json").content(request)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsByteArray());
        String id = created.get("id").asText();
        String publicId = created.get("publicId").asText();
        assertTrue(publicId.matches("SGO[A-Z0-9]{8}"));
        assertEquals(publicId, publicId("free_transports", id));
        mvc.perform(post("/api/free-transports/" + id + "/withdraw").with(user(DRIVER)).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.publicId").value(publicId));
        mvc.perform(get("/api/free-transports/" + id).with(user(DRIVER)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.publicId").value(publicId));
    }

    @Test
    void adminSearchNormalizesIdAndKeepsFiltersAndPaging() throws Exception {
        String id = publicId("passenger_requests", PASSENGER);
        for (String query : List.of(id, "#" + id, "  #" + id.toLowerCase() + "  ")) {
            mvc.perform(get("/api/admin/orders").param("q", query).with(user(ADMIN).roles("ADMIN")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.items[0].id").value(PASSENGER))
                    .andExpect(jsonPath("$.items[0].publicId").value(id));
        }
        mvc.perform(get("/api/admin/orders").param("q", id).param("status", "CANCELLED")
                .with(user(ADMIN).roles("ADMIN"))).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/admin/orders").param("q", id).param("page", "1").param("size", "1")
                        .with(user(ADMIN).roles("ADMIN"))).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get("/api/admin/orders").param("q", id.substring(0, 10)).with(user(ADMIN).roles("ADMIN")))
                .andExpect(jsonPath("$.totalElements").value(0));
        String tripId = publicId("trips", TRIP);
        mvc.perform(get("/api/admin/listings").param("q", "#" + tripId.toLowerCase()).with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(TRIP))
                .andExpect(jsonPath("$.items[0].publicId").value(tripId));
        mvc.perform(get("/api/admin/listings").param("q", tripId).param("type", "CARGO")
                .with(user(ADMIN).roles("ADMIN"))).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/admin/orders").param("q", id).with(user(CLIENT))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/listings").param("q", tripId)).andExpect(status().isUnauthorized());
    }

    @Test
    void adminCanOpenListingDirectlyByTypeAndId() throws Exception {
        mvc.perform(get("/api/admin/listings/TRIP/{id}", TRIP).with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TRIP))
                .andExpect(jsonPath("$.publicId").value(publicId("trips", TRIP)));
        mvc.perform(get("/api/admin/listings/CARGO/{id}", TRIP).with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void complaintKeepsTheIndividualOrderIdAfterCancellationAndCannotBeForged() throws Exception {
        String id = publicId("passenger_requests", PASSENGER);
        JsonNode created = json.readTree(mvc.perform(post("/api/complaints").with(user(CLIENT)).with(csrf())
                        .contentType("application/json").content("{\"orderType\":\"PASSENGER\",\"orderId\":\"" + PASSENGER
                                + "\",\"reason\":\"OTHER\",\"description\":\"Проверка номера заказа\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.orderPublicId").value(id))
                .andReturn().getResponse().getContentAsByteArray());
        mvc.perform(post("/api/passenger-requests/" + PASSENGER + "/cancel").with(user(CLIENT)).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.publicId").value(id));
        String complaint = created.get("id").asText();
        mvc.perform(get("/api/admin/complaints/" + complaint).with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.orderId").value(PASSENGER))
                .andExpect(jsonPath("$.orderPublicId").value(id));
        mvc.perform(get("/api/admin/orders/PASSENGER/" + PASSENGER).with(user(ADMIN).roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.publicId").value(id));
        mvc.perform(get("/api/orders/PASSENGER/" + PASSENGER + "/history").with(user("driver1@demo.test")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/complaints/" + complaint).with(user("driver1@demo.test"))).andExpect(status().isNotFound());
        mvc.perform(post("/api/complaints").with(user("driver1@demo.test")).with(csrf())
                        .contentType("application/json").content("{\"orderType\":\"PASSENGER\",\"orderId\":\"" + PASSENGER
                                + "\",\"reason\":\"OTHER\",\"description\":\"Чужая заявка\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void myActivityUsesRequestIdInsteadOfItsPublicationId() throws Exception {
        JsonNode body = json.readTree(mvc.perform(get("/api/my/activity").param("role", "client")
                        .param("section", "orders").param("size", "50").with(user(CLIENT)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
        boolean found = false;
        for (JsonNode item : body.get("items")) {
            if (item.get("id").asText().equals("passenger:" + PASSENGER)) {
                assertEquals(publicId("passenger_requests", PASSENGER), item.get("publicId").asText());
                found = true;
            }
        }
        assertTrue(found);
    }

    @Test
    void generatorRetriesACollisionAndDoesNotReuseDeletedIds() {
        assertCollisionRetry();
        String removed = publicId("free_transport_requests", FREE);
        jdbc.update("delete from free_transport_requests where id=?::uuid", FREE);
        assertEquals(removed, jdbc.queryForObject("select public_id from public_ids where entity_table='free_transport_requests' and entity_id=?::uuid", String.class, FREE));
    }

    @Test
    void repeatedCollisionChecksLeaveGeneratorUsable() {
        // A constant seed exhausts the generator's 100 retries as reservations accumulate.
        for (int i = 0; i < 128; i++) assertCollisionRetry();
        assertTrue(reserve(UUID.randomUUID()).matches("SGO[A-Z0-9]{8}"));
    }

    private void assertCollisionRetry() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        double seed = ThreadLocalRandom.current().nextDouble(-1.0, 1.0);
        try {
            // Replaying one fresh seed forces a collision only inside this check.
            setSeed(seed);
            String one = reserve(first);
            setSeed(seed);
            String two = reserve(second);
            assertTrue(one.matches("SGO[A-Z0-9]{8}"));
            assertTrue(two.matches("SGO[A-Z0-9]{8}"));
            assertNotEquals(one, two);
            assertEquals(one, reserve(first));
        } finally {
            // setseed is session state: transaction rollback does not restore it.
            // Reset this same transaction-bound connection before it returns to the pool.
            setSeed(ThreadLocalRandom.current().nextDouble(-1.0, 1.0));
        }
    }

    private void setSeed(double seed) {
        jdbc.execute("select setseed(" + seed + ")");
    }

    @Test
    void databaseRejectsChangingAnIssuedId() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update trips set public_id='SGO00000000' where id=?::uuid", TRIP));
    }

    @Test
    void databaseRejectsDeletingAReservation() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "delete from public_ids where entity_table='trips' and entity_id=?::uuid", TRIP));
    }

    private String publicId(String table, String id) {
        assertTrue(TABLES.contains(table));
        return jdbc.queryForObject("select public_id from " + table + " where id=?::uuid", String.class, id);
    }

    private String reserve(UUID id) {
        return jdbc.queryForObject("select reserve_public_id('trips', ?)", String.class, id);
    }
}
