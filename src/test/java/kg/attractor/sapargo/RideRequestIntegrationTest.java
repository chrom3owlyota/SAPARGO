package kg.attractor.sapargo;

import kg.attractor.sapargo.models.RideRequest;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.RideRequestRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class RideRequestIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired RideRequestRepository rideRequests;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();
    private final String fromKey = "ride-test-from:" + UUID.randomUUID();
    private final String toKey = "ride-test-to:" + UUID.randomUUID();

    @AfterEach
    void cleanup() {
        for (UUID id : testUsers) {
            jdbc.update("delete from ride_requests where passenger_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    @Test
    void passengerCreatesRequestWithAllFieldsAndSeesItInMine() throws Exception {
        User passenger = account("+996700123456");
        OffsetDateTime departure = future(1);

        JsonNode created = create(passenger, body(departure))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.passenger.id").value(passenger.getId().toString()))
                .andExpect(jsonPath("$.passenger.name").value("Ride test"))
                .andExpect(jsonPath("$.passenger.phone").doesNotExist())
                .andExpect(jsonPath("$.from.localityKey").value(fromKey))
                .andExpect(jsonPath("$.to.localityName").value("Нарын"))
                .andExpect(jsonPath("$.passengers").value(2))
                .andExpect(jsonPath("$.baggage").value(true))
                .andExpect(jsonPath("$.desiredPrice").value("700.00"))
                .andExpect(jsonPath("$.comment").value("Выезд утром"))
                .andExpect(jsonPath("$.contactMethod").value("WHATSAPP"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn().getResponse().getContentAsString().transform(this::read);

        UUID id = UUID.fromString(created.get("id").asText());
        RideRequest saved = rideRequests.findById(id).orElseThrow();
        assertEquals(2, saved.getPassengers());
        assertTrue(saved.isBaggage());
        assertEquals(new BigDecimal("700.00"), saved.getDesiredPrice());
        assertEquals(departure.withNano(0).toInstant(), saved.getDepartureAt().toInstant());

        mvc.perform(get("/api/ride-requests/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contactMethod").value("WHATSAPP"));
        mvc.perform(get("/api/my/ride-requests").with(user(passenger.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void optionalFieldsMayBeEmpty() throws Exception {
        User passenger = account("+996700123456");
        Map<String, Object> body = body(future(1));
        body.remove("desiredPrice");
        body.put("priceNegotiable", true);
        body.put("comment", "   ");
        body.put("baggage", false);
        body.put("contactMethod", "CALL");
        create(passenger, body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.desiredPrice").isEmpty())
                .andExpect(jsonPath("$.comment").isEmpty())
                .andExpect(jsonPath("$.baggage").value(false));
    }

    @Test
    void requestWithoutPhoneIsRejectedAndNotSaved() throws Exception {
        User passenger = account(null);
        create(passenger, body(future(1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("phone_required"));
        assertEquals(0L, jdbc.queryForObject("select count(*) from ride_requests where passenger_id = ?",
                Long.class, passenger.getId()));
    }

    @Test
    void invalidFieldsAreRejectedWithoutSaving() throws Exception {
        User passenger = account("+996700123456");
        Map<String, Object> past = body(OffsetDateTime.now(ZoneOffset.ofHours(6)).minusMinutes(5));
        create(passenger, past)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.departureAt").value("must_be_future"));
        Map<String, Object> utc = body(future(1));
        utc.put("departureAt", OffsetDateTime.now(ZoneOffset.UTC).plusDays(1).withNano(0).toString());
        create(passenger, utc)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.departureAt").value("invalid"));
        Map<String, Object> samePoint = body(future(1));
        samePoint.put("to", samePoint.get("from"));
        create(passenger, samePoint)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.to").value("same_as_from"));
        Map<String, Object> tooMany = body(future(1));
        tooMany.put("passengers", 9);
        create(passenger, tooMany)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.passengers").value("out_of_range"));
        assertEquals(0L, jdbc.queryForObject("select count(*) from ride_requests where passenger_id = ?",
                Long.class, passenger.getId()));
    }

    @Test
    void passengerCountIsLimitedByVehicleType() throws Exception {
        User passenger = account("+996700123456");
        for (var limit : List.of(Map.entry("CAR", 3), Map.entry("MINIVAN", 6))) {
            Map<String, Object> tooMany = body(future(1));
            tooMany.put("vehicleType", limit.getKey());
            tooMany.put("passengers", limit.getValue() + 1);
            create(passenger, tooMany)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.passengers").value("out_of_range"));
            Map<String, Object> allowed = body(future(1));
            allowed.put("vehicleType", limit.getKey());
            allowed.put("passengers", limit.getValue());
            create(passenger, allowed).andExpect(status().isCreated())
                    .andExpect(jsonPath("$.passengers").value(limit.getValue()));
        }
        Map<String, Object> anyType = body(future(1));
        anyType.put("passengers", 8);
        create(passenger, anyType).andExpect(status().isCreated());
        assertEquals(3L, jdbc.queryForObject("select count(*) from ride_requests where passenger_id = ?",
                Long.class, passenger.getId()));
    }

    @Test
    void searchFindsOnlyOpenFutureRequestsByLocalityAndDateNearestFirst() throws Exception {
        User passenger = account("+996700123456");
        OffsetDateTime later = future(2).withHour(18);
        OffsetDateTime earlier = later.withHour(9);
        String laterId = id(create(passenger, body(later)));
        String earlierId = id(create(passenger, body(earlier)));
        String cancelledId = id(create(passenger, body(earlier.plusHours(1))));
        String pastId = id(create(passenger, body(earlier.plusHours(2))));
        cancel(passenger, cancelledId).andExpect(status().isOk());
        jdbc.update("update ride_requests set departure_at = ? where id = ?",
                OffsetDateTime.now().minusHours(1), UUID.fromString(pastId));
        String otherRoute = id(create(passenger, withRoute(body(earlier), "ride-other:" + UUID.randomUUID())));

        String date = later.toLocalDate().toString();
        mvc.perform(get("/api/ride-requests").param("fromLocalityKey", fromKey)
                        .param("toLocalityKey", toKey).param("date", date))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].id").value(earlierId))
                .andExpect(jsonPath("$.items[1].id").value(laterId))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(cancelledId))))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(pastId))))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(otherRoute))));
        mvc.perform(get("/api/ride-requests").param("fromLocalityKey", fromKey).param("toLocalityKey", toKey)
                        .param("date", later.plusDays(1).toLocalDate().toString()))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/ride-requests/{id}", pastId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/api/ride-requests").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    void searchSortsAreStableAcrossPagesAndKeepFilters() throws Exception {
        User passenger = account("+996700123456");
        OffsetDateTime base = future(2).withHour(8);
        String last = id(create(passenger, withPassengers(body(base.plusHours(3)), 2)));
        String first = id(create(passenger, withPassengers(body(base.plusHours(1)), 4)));
        String middle = id(create(passenger, withPassengers(body(base.plusHours(2)), 2)));
        jdbc.update("update ride_requests set created_at = now() - interval '3 hours' where id = ?", UUID.fromString(first));
        jdbc.update("update ride_requests set created_at = now() - interval '2 hours' where id = ?", UUID.fromString(middle));
        jdbc.update("update ride_requests set created_at = now() - interval '1 hours' where id = ?", UUID.fromString(last));

        assertEquals(List.of(first, middle, last), sortedIds(null));
        assertEquals(List.of(first, middle, last), sortedIds("DEPARTURE"));
        assertEquals(List.of(last, middle, first), sortedIds("PUBLISHED"));
        assertEquals(List.of(first, middle, last), sortedIds("PASSENGERS_DESC"));
        assertEquals(List.of(middle, last, first), sortedIds("PASSENGERS_ASC"));

        mvc.perform(get("/api/ride-requests").param("fromLocalityKey", fromKey).param("toLocalityKey", toKey)
                        .param("sort", "PASSENGERS_ASC").param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items[0].id").value(last));
        mvc.perform(get("/api/ride-requests").param("fromLocalityKey", fromKey).param("toLocalityKey", toKey)
                        .param("sort", "PASSENGERS_ASC").param("minSeats", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(first));
        mvc.perform(get("/api/ride-requests").param("sort", "PRICE_ASC"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    void onlyAuthorCancelsAndRepeatedCancelReturnsRecordUnchanged() throws Exception {
        User passenger = account("+996700123456");
        User driver = account("+996700654321");
        String id = id(create(passenger, body(future(1))));

        cancel(driver, id)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
        assertEquals(RideRequestStatus.OPEN, rideRequests.findById(UUID.fromString(id)).orElseThrow().getStatus());

        String updatedAt = cancel(passenger, id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.active").value(false))
                .andReturn().getResponse().getContentAsString().transform(this::read).get("updatedAt").asText();
        cancel(passenger, id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.updatedAt").value(updatedAt));
        cancel(driver, id).andExpect(status().isForbidden());
        cancel(passenger, UUID.randomUUID().toString()).andExpect(status().isNotFound());
        mvc.perform(get("/api/ride-requests").param("fromLocalityKey", fromKey).param("toLocalityKey", toKey))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(id))));
    }

    @Test
    void pastOpenRequestCannotBeCancelled() throws Exception {
        User passenger = account("+996700123456");
        String id = id(create(passenger, body(future(1))));
        jdbc.update("update ride_requests set departure_at = ? where id = ?",
                OffsetDateTime.now().minusHours(1), UUID.fromString(id));
        cancel(passenger, id)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("publication_closed"));
        assertEquals(RideRequestStatus.OPEN, rideRequests.findById(UUID.fromString(id)).orElseThrow().getStatus());
    }

    @Test
    void personalListShowsOnlyOwnRequests() throws Exception {
        User first = account("+996700123456");
        User second = account("+996700654321");
        String own = id(create(first, body(future(1))));
        create(second, body(future(1)));
        mvc.perform(get("/api/my/ride-requests").with(user(first.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(own));
    }

    private org.springframework.test.web.servlet.ResultActions create(User user, Map<String, Object> body) throws Exception {
        return mvc.perform(json(post("/api/ride-requests"), body).with(user(user.getEmail())));
    }

    private org.springframework.test.web.servlet.ResultActions cancel(User user, String id) throws Exception {
        return mvc.perform(post("/api/ride-requests/{id}/cancel", id).with(csrf()).with(user(user.getEmail())));
    }

    private String id(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        return read(result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private JsonNode read(String json) {
        return mapper.readTree(json);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) {
        return request.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
    }

    private Map<String, Object> body(OffsetDateTime departure) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", location("Бишкек", fromKey));
        body.put("to", location("Нарын", toKey));
        body.put("departureAt", departure.withNano(0).toString());
        body.put("passengers", 2);
        body.put("baggage", true);
        body.put("desiredPrice", "700.00");
        body.put("comment", "Выезд утром");
        body.put("contactMethod", "WHATSAPP");
        return body;
    }

    private List<String> sortedIds(String sort) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/ride-requests")
                .param("fromLocalityKey", fromKey).param("toLocalityKey", toKey);
        if (sort != null) request.param("sort", sort);
        JsonNode page = read(mvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        List<String> ids = new ArrayList<>();
        page.get("items").forEach(item -> ids.add(item.get("id").asText()));
        return ids;
    }

    private Map<String, Object> withPassengers(Map<String, Object> body, int passengers) {
        body.put("passengers", passengers);
        return body;
    }

    private Map<String, Object> withRoute(Map<String, Object> body, String toLocalityKey) {
        body.put("to", location("Каракол", toLocalityKey));
        return body;
    }

    private static Map<String, Object> location(String label, String key) {
        Map<String, Object> location = new LinkedHashMap<>();
        location.put("label", label);
        location.put("latitude", 42.87);
        location.put("longitude", TestPoints.longitude(label));
        location.put("localityKey", key);
        location.put("localityName", label);
        return location;
    }

    private User account(String phone) {
        User user = new User();
        user.setName("Ride test");
        user.setEmail("ride-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone(phone);
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        return user;
    }

    private static OffsetDateTime future(int days) {
        return OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(days);
    }
}
