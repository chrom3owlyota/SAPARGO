package kg.attractor.sapargo;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql({"/db/reusable-demo-data.sql", "/db/mentor/free-transport-demo.sql", "/db/complaints-accepted-orders.sql"})
class OrderLifecycleIntegrationTest {
    private static final String DRIVER = "driver2@demo.test";
    private static final String OTHER_DRIVER = "driver1@demo.test";
    private static final String CLIENT = "client1@demo.test";
    private static final String OTHER_CLIENT = "client2@demo.test";
    private static final String TRIP = "a5de4d25-3b67-5e98-868b-d72ea4cd3f69";
    private static final String PASSENGER_REQUEST = "9a53207c-100e-5684-9643-d84ca34114fb";
    private static final String CARGO = "c57ec37d-ec0e-52c8-8b3f-3ecd75c35914";
    private static final String ANIMALS = "caa86e97-0d3d-5c7f-844e-2412fd6d6564";
    private static final String PARCEL = "dfcbc8cd-b77e-5306-840f-f758cc9166ab";
    private static final String RIDE = "836e5db0-0ebf-5703-b17e-42fdf951e533";
    private static final String FREE = "6bd48276-4243-5a59-a01d-6ad63328a419";
    private static final String OPEN_LISTING = "d3e74540-2a4f-524b-8f27-66f7feb2db29";
    private static final String PENDING_FREE = "d90b0520-1389-5bb6-8976-b9e165064c9c";
    private static final String FREE_LISTING = "66be4358-982c-5e5f-bd50-ed09287438ac";
    private static final String BISHKEK = """
            {"label":"Бишкек","latitude":42.8746,"longitude":74.5698,"localityKey":"kg:bishkek","localityName":"Бишкек"}""";
    private static final String TOKMOK = """
            {"label":"Токмок","latitude":42.8421,"longitude":75.3015,"localityKey":"kg:tokmok","localityName":"Токмок"}""";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired EntityManager entities;

    @BeforeEach
    void initialize() {
        jdbc.update("delete from user_restrictions");
        jdbc.update("delete from commission_settings");
        jdbc.update("insert into commission_settings(id,scope,enabled,percent,updated_by,updated_at) "
                + "select gen_random_uuid(),'GENERAL',true,10,id,now() from users where email = ?", OTHER_CLIENT);
        jdbc.update("update trips set status = 'PUBLISHED', removed_at = null, "
                + "departure_at = now() + interval '7 days' where id = ?::uuid", TRIP);
        jdbc.update("update cargo_requests set departure_at = now() + interval '7 days', removed_at = null "
                + "where id in (?::uuid, ?::uuid)", CARGO, ANIMALS);
        jdbc.update("update cargo_requests set cargo_type = 'Мебель' where id = ?::uuid", CARGO);
        jdbc.update("update ride_requests set departure_at = now() + interval '7 days', removed_at = null "
                + "where id = ?::uuid", RIDE);
        jdbc.update("update ride_offers set status = 'NOT_SELECTED' where ride_request_id = ?::uuid "
                + "and status in ('ACCEPTED', 'CANCELLED') and id not in (select id from ride_offers "
                + "where ride_request_id = ?::uuid and status = 'ACCEPTED' order by created_at desc limit 1)", RIDE, RIDE);
        jdbc.update("delete from order_cancellations where order_id = ?::uuid", RIDE);
        jdbc.update("delete from notifications where link = ?", "/details.html?type=ride&id=" + RIDE);
        jdbc.update("update free_transports set status = 'OPEN', removed_at = null, price_unit = 'PER_TRIP', price = 2500, "
                + "available_from = date_trunc('day', now() at time zone 'Asia/Bishkek') at time zone 'Asia/Bishkek', "
                + "available_until = now() + interval '7 days' where id = ?::uuid", OPEN_LISTING);
        jdbc.update("update free_transports set status = 'BOOKED', removed_at = null, price_unit = 'PER_TRIP', price = 2800, "
                + "available_from = date_trunc('day', now() at time zone 'Asia/Bishkek') at time zone 'Asia/Bishkek', "
                + "available_until = now() + interval '7 days' where id = ?::uuid", FREE_LISTING);
        jdbc.update("update free_transport_requests set requested_date = (now() at time zone 'Asia/Bishkek')::date + 1, "
                + "agreed_price = null, status = case when id = ?::uuid then 'PENDING' else status end "
                + "where id in (?::uuid, ?::uuid)", PENDING_FREE, PENDING_FREE, FREE);
        jdbc.update("update free_transport_requests set status = 'ACCEPTED' where id = ?::uuid", FREE);
    }

    @Test
    void futureOrdersCannotBeCompletedAndRejectedAttemptChangesNothing() throws Exception {
        jdbc.update("update parcel_offers set pickup_at = now() + interval '1 day' where parcel_order_id = ?::uuid", PARCEL);
        entities.clear();
        List<String> paths = List.of("/api/trips/" + TRIP, "/api/cargo-requests/" + CARGO,
                "/api/animal-requests/" + ANIMALS, "/api/parcel-orders/" + PARCEL,
                "/api/ride-requests/" + RIDE, "/api/free-transport-requests/" + FREE);
        for (String path : paths) {
            postAs(DRIVER, path + "/complete", null)
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("departure_not_reached"));
        }
        assertEquals("PUBLISHED", value("select status from trips where id = ?", TRIP));
        assertEquals("CONFIRMED", value("select status from passenger_requests where id = ?", PASSENGER_REQUEST));
        assertEquals("DRIVER_SELECTED", value("select status from cargo_requests where id = ?", CARGO));
        assertEquals("DRIVER_SELECTED", value("select status from ride_requests where id = ?", RIDE));
        assertEquals("ACCEPTED", value("select status from free_transport_requests where id = ?", FREE));
        assertEquals(0, count("select count(*) from balance_operations where order_id in ('" + PASSENGER_REQUEST
                + "','" + CARGO + "','" + ANIMALS + "','" + PARCEL + "','" + RIDE + "','" + FREE + "')"));
        mvc.perform(get("/api/passenger-requests/" + PASSENGER_REQUEST + "/review").with(user(DRIVER)))
                .andExpect(jsonPath("$.canReview").value(false));
    }

    @Test
    void departureTimeAllowsCompletionButDoesNotCompleteByItself() throws Exception {
        jdbc.update("update trips set departure_at = now() - interval '1 minute' where id = ?::uuid", TRIP);
        entities.clear();
        mvc.perform(get("/api/trips/" + TRIP)).andExpect(jsonPath("$.status").value("PUBLISHED"));
        postAs(DRIVER, "/api/trips/" + TRIP + "/complete", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        postAs(DRIVER, "/api/trips/" + TRIP + "/complete", null).andExpect(status().isOk());
        assertEquals(1, count("select count(*) from balance_operations where order_id = '" + PASSENGER_REQUEST + "'"));
    }

    @Test
    void completionOfAFreeTransportOrderWaitsForTheRequestedDayInBishkek() throws Exception {
        LocalDate tomorrow = LocalDate.now(ZoneOffset.ofHours(6)).plusDays(1);
        jdbc.update("update free_transport_requests set requested_date = ? where id = ?::uuid", tomorrow, FREE);
        entities.clear();
        mvc.perform(get("/api/my/free-transport-requests").with(user(DRIVER)))
                .andExpect(jsonPath("$.items[?(@.id == '" + FREE + "')].departed").value(false));
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("departure_not_reached"));
        Departures.reach(jdbc);
        entities.clear();
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", null).andExpect(status().isOk());
    }

    @Test
    void driverRefusalReturnsActualPassengerPublicationToSearch() throws Exception {
        postAs(DRIVER, "/api/ride-requests/" + RIDE + "/cancel", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.active").value(true));
        postAs(DRIVER, "/api/ride-requests/" + RIDE + "/cancel", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("OPEN"));
        assertEquals(0, count("select count(*) from ride_offers where status = 'ACCEPTED' and ride_request_id = '"
                + RIDE + "'"));
        assertEquals(1, count("select count(*) from order_cancellations where order_id = '" + RIDE + "'"));
        entities.flush();
        assertEquals("returned_to_search", value("select reason_code from notifications n join users u "
                + "on u.id = n.recipient_id where u.email = ? and n.type = 'ORDER_CANCELLED'", CLIENT));
        mvc.perform(get("/api/ride-requests").param("fromLocalityKey", "kg:bishkek")
                        .param("toLocalityKey", "kg:cholpon-ata").param("size", "50"))
                .andExpect(jsonPath("$.items[*].id", hasItem(RIDE)));
        postAs(OTHER_DRIVER, "/api/ride-requests/" + RIDE + "/offers", "{\"price\":650}")
                .andExpect(status().isCreated());
    }

    @Test
    void expiredPassengerPublicationIsNotReturnedToSearch() throws Exception {
        jdbc.update("update ride_requests set departure_at = now() - interval '1 hour' where id = ?::uuid", RIDE);
        entities.clear();
        postAs(DRIVER, "/api/ride-requests/" + RIDE + "/cancel", null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        entities.flush();
        assertEquals("repost_needed", value("select reason_code from notifications n join users u "
                + "on u.id = n.recipient_id where u.email = ? and n.type = 'ORDER_CANCELLED'", CLIENT));
        mvc.perform(get("/api/ride-requests").param("size", "50"))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(RIDE))));
    }

    @Test
    void negotiatedFreeTransportPriceIsFixedOnAcceptanceAndChargedOnce() throws Exception {
        jdbc.update("update free_transports set price_unit = 'NEGOTIABLE', price = null where id = ?::uuid", OPEN_LISTING);
        jdbc.update("update driver_balances set amount = 0");
        entities.clear();
        postAs(OTHER_DRIVER, "/api/free-transport-requests/" + PENDING_FREE + "/accept", null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.agreedPrice").value("required"));
        assertEquals("PENDING", value("select status from free_transport_requests where id = ?", PENDING_FREE));
        postAs(OTHER_DRIVER, "/api/free-transport-requests/" + PENDING_FREE + "/accept", "{\"agreedPrice\":2400}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.agreedPrice").value(2400.00));
        mvc.perform(get("/api/my/free-transport-requests").with(user(CLIENT)))
                .andExpect(jsonPath("$.items[?(@.id == '" + PENDING_FREE + "')].agreedPrice").value(2400.00));
        Departures.reach(jdbc);
        entities.clear();
        postAs(OTHER_DRIVER, "/api/free-transport-requests/" + PENDING_FREE + "/complete", "{\"totalPrice\":10}")
                .andExpect(status().isOk());
        postAs(OTHER_DRIVER, "/api/free-transport-requests/" + PENDING_FREE + "/complete", "{\"totalPrice\":10}")
                .andExpect(status().isOk());
        assertEquals(new BigDecimal("2400.00"), jdbc.queryForObject(
                "select order_amount from balance_operations where order_id = ?::uuid", BigDecimal.class, PENDING_FREE));
        assertEquals(new BigDecimal("-240.00"), jdbc.queryForObject(
                "select amount from balance_operations where order_id = ?::uuid", BigDecimal.class, PENDING_FREE));
        assertEquals(1, count("select count(*) from balance_operations where order_id = '" + PENDING_FREE + "'"));
    }

    @Test
    void fixedPriceIsCopiedOnAcceptanceAndLaterListingChangesDoNotReprice() throws Exception {
        postAs(OTHER_DRIVER, "/api/free-transport-requests/" + PENDING_FREE + "/accept", "{\"agreedPrice\":1}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.agreedPrice").value(2500.00));
        jdbc.update("update free_transports set price = 99999 where id = ?::uuid", OPEN_LISTING);
        Departures.reach(jdbc);
        entities.clear();
        postAs(OTHER_DRIVER, "/api/free-transport-requests/" + PENDING_FREE + "/complete", null).andExpect(status().isOk());
        assertEquals(new BigDecimal("2500.00"), jdbc.queryForObject(
                "select order_amount from balance_operations where order_id = ?::uuid", BigDecimal.class, PENDING_FREE));
    }

    @Test
    void missingAmountIsNeverTreatedAsZeroEvenWithoutCommission() throws Exception {
        jdbc.update("delete from commission_settings");
        jdbc.update("update free_transports set price_unit = 'NEGOTIABLE', price = null "
                + "where id = '" + FREE_LISTING + "'");
        Departures.reach(jdbc);
        entities.clear();
        postAs(DRIVER, "/api/free-transport-requests/" + FREE + "/complete", null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("order_total_required"));
        assertEquals("ACCEPTED", value("select status from free_transport_requests where id = ?", FREE));
        assertEquals(0, count("select count(*) from balance_operations where order_id = '" + FREE + "'"));
    }

    @Test
    void ownerEditsActivePublicationAndOthersCannot() throws Exception {
        String cargo = id(postAs(CLIENT, "/api/cargo-requests", cargo("Мебель", "3000")).andExpect(status().isCreated()));
        putAs(CLIENT, "/api/cargo-requests/" + cargo, cargo("Холодильник", "3500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cargoType").value("Холодильник"))
                .andExpect(jsonPath("$.budget").value("3500.00"));
        String structured = cargo("Холодильник", "3500").replace(
                "\"dimensions\":\"2 x 1 x 1 м\"", "\"lengthM\":2.5,\"widthM\":1.2,\"heightM\":1");
        putAs(CLIENT, "/api/cargo-requests/" + cargo, structured)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lengthM").value("2.50"))
                .andExpect(jsonPath("$.widthM").value("1.20"))
                .andExpect(jsonPath("$.heightM").value("1.00"));
        putAs(OTHER_CLIENT, "/api/cargo-requests/" + cargo, cargo("Чужое", "1")).andExpect(status().isForbidden());
        putAs(CLIENT, "/api/cargo-requests/" + cargo, cargo(" ", "1")).andExpect(status().isBadRequest());
        putAs(CLIENT, "/api/animal-requests/" + cargo, "{}").andExpect(status().isBadRequest());

        String ride = id(postAs(CLIENT, "/api/ride-requests", ride(2)).andExpect(status().isCreated()));
        putAs(CLIENT, "/api/ride-requests/" + ride, ride(3))
                .andExpect(status().isOk()).andExpect(jsonPath("$.passengers").value(3));
        putAs(OTHER_CLIENT, "/api/ride-requests/" + ride, ride(1)).andExpect(status().isForbidden());
    }

    @Test
    void agreedOrdersCannotBeChangedOneSided() throws Exception {
        putAs(CLIENT, "/api/cargo-requests/" + CARGO, cargo("Другой груз", "1"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("publication_locked"));
        putAs(CLIENT, "/api/ride-requests/" + RIDE, ride(4))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("publication_locked"));
        putAs(DRIVER, "/api/trips/" + TRIP, trip())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("publication_locked"));
        putAs(DRIVER, "/api/free-transports/" + FREE_LISTING, freeTransport())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("publication_locked"));
        assertEquals("Мебель", value("select cargo_type from cargo_requests where id = ?", CARGO));

        jdbc.update("update passenger_requests set status = 'PENDING' where id = ?::uuid", PASSENGER_REQUEST);
        jdbc.update("update parcel_requests set status = 'PRICE_OFFERED' where trip_id = ?::uuid", TRIP);
        entities.clear();
        putAs(DRIVER, "/api/trips/" + TRIP, trip())
                .andExpect(status().isOk()).andExpect(jsonPath("$.comment").value("Выезд уточнён"));
    }

    @Test
    void closedPublicationsCannotBeEditedButCanBePublishedAgain() throws Exception {
        String ride = id(postAs(CLIENT, "/api/ride-requests", ride(2)).andExpect(status().isCreated()));
        postAs(CLIENT, "/api/ride-requests/" + ride + "/cancel", null).andExpect(status().isOk());
        putAs(CLIENT, "/api/ride-requests/" + ride, ride(2))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("publication_closed"));
        jdbc.update("update cargo_requests set status = 'OPEN', departure_at = now() - interval '1 hour' where id = ?::uuid",
                CARGO);
        entities.clear();
        putAs(CLIENT, "/api/cargo-requests/" + CARGO, cargo("Мебель", "3000"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("publication_closed"));
        postAs(CLIENT, "/api/ride-requests", ride(2)).andExpect(status().isCreated());
    }

    private static String departure() {
        return OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(3).truncatedTo(ChronoUnit.MINUTES).toString();
    }

    private static String cargo(String type, String budget) {
        return """
                {"from":%s,"to":%s,"departureAt":"%s","cargoType":"%s","vehicleType":"PORTER","weightKg":120,
                 "dimensions":"2 x 1 x 1 м","budget":%s,"loaders":1,"contactMethod":"CALL"}"""
                .formatted(BISHKEK, TOKMOK, departure(), type, budget);
    }

    private static String ride(int passengers) {
        return """
                {"from":%s,"to":%s,"departureAt":"%s","passengers":%d,"priceNegotiable":true,"baggage":false,"contactMethod":"CALL"}"""
                .formatted(BISHKEK, TOKMOK, departure(), passengers);
    }

    private static String trip() {
        return """
                {"from":%s,"to":%s,"departureAt":"%s","offeredSeats":1,"pricePerPassenger":700,"allowsParcels":true,"parcelPriceNegotiable":true,
                 "allowsBaggage":true,"comment":"Выезд уточнён","contactMethod":"CALL"}"""
                .formatted(BISHKEK, TOKMOK, departure());
    }

    private static String freeTransport() {
        return """
                {"mode":"ROUTE","from":%s,"to":%s,"availableFrom":"%s","availableUntil":"%s","priceUnit":"PER_TRIP",
                 "price":3000,"contactMethod":"CALL"}"""
                .formatted(BISHKEK, TOKMOK, departure(), OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(5)
                        .truncatedTo(ChronoUnit.MINUTES));
    }

    private String id(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray()).get("id").asText();
    }

    private String value(String sql, String id) {
        return jdbc.queryForObject(sql, String.class, id.contains("@") ? id : UUID.fromString(id));
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    private ResultActions postAs(String email, String path, String body) throws Exception {
        return send(post(path), email, body);
    }

    private ResultActions putAs(String email, String path, String body) throws Exception {
        return send(put(path), email, body);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String email, String body) throws Exception {
        request.with(user(email)).with(csrf());
        if (body != null) request.contentType("application/json").content(body);
        return mvc.perform(request);
    }
}
