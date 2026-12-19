package kg.attractor.sapargo;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Основной сценарий поездки через HTTP API: водитель публикует поездку, пассажир просит место,
 * водитель подтверждает, обе стороны видят результат. Сценарий описан в #331.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Sql("/db/reusable-demo-data.sql")
class TripBookingScenarioIntegrationTest {
    private static final RequestPostProcessor DRIVER = user("driver1@demo.test");
    private static final RequestPostProcessor PASSENGER = user("client1@demo.test");
    private static final RequestPostProcessor STRANGER = user("client2@demo.test");
    private static final String DRIVER_PHONE = "+996000000001";
    private static final String BISHKEK = """
            {"label":"Бишкек","latitude":42.8746,"longitude":74.5698,"localityKey":"kg:bishkek","localityName":"Бишкек"}""";
    private static final String KARAKOL = """
            {"label":"Каракол","latitude":42.4907,"longitude":78.3936,"localityKey":"kg:karakol","localityName":"Каракол"}""";

    @Autowired MockMvc mvc;
    @PersistenceContext EntityManager entities;
    @Autowired JdbcTemplate jdbc;

    @Test
    void negotiableSeatIsSearchableAndCommissionIsBasedOnConfirmedPrice() throws Exception {
        jdbc.update("delete from commission_settings");
        jdbc.update("""
                insert into commission_settings(id, scope, enabled, percent, updated_by, updated_at)
                select ?, 'GENERAL', true, 10, id, now() from users where email = 'driver1@demo.test'
                """, UUID.randomUUID());
        var departure = OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(2).truncatedTo(ChronoUnit.MINUTES);
        String trip = id(mvc.perform(post("/api/trips").with(DRIVER).with(csrf()).contentType("application/json")
                        .content("""
                                {"from":%s,"to":%s,"departureAt":"%s","offeredSeats":2,"priceNegotiable":true,
                                 "allowsParcels":true,"parcelPrice":350,"allowsBaggage":false,"contactMethod":"CALL"}
                                """.formatted(BISHKEK, KARAKOL, departure)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pricePerPassenger").isEmpty())
                .andExpect(jsonPath("$.parcelPrice").value("350.00")));
        mvc.perform(get("/api/trips").param("date", departure.toLocalDate().toString())
                        .param("fromLocalityKey", "kg:bishkek").param("toLocalityKey", "kg:karakol")
                        .param("maxPrice", "1").param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(trip)));
        String request = id(mvc.perform(post("/api/trips/{id}/passenger-requests", trip)
                        .with(PASSENGER).with(csrf())).andExpect(status().isCreated()));
        String confirm = "/api/passenger-requests/" + request + "/confirm";
        mvc.perform(post(confirm).with(DRIVER).with(csrf()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.agreedPrice").value("required"));
        for (String amount : new String[]{"0", "0.5", "1500.50", "20001"}) {
            mvc.perform(post(confirm).with(DRIVER).with(csrf()).contentType("application/json")
                            .content("{\"agreedPrice\":" + amount + "}"))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.agreedPrice").exists());
        }
        mvc.perform(get("/api/trips/{id}", trip)).andExpect(jsonPath("$.availableSeats").value(2));
        for (int amount : new int[]{875, 1}) {
            mvc.perform(post(confirm).with(DRIVER).with(csrf()).contentType("application/json")
                            .content("{\"agreedPrice\":" + amount + "}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.agreedPrice").value("875.00"));
        }
        mvc.perform(get("/api/trips/{id}", trip)).andExpect(jsonPath("$.availableSeats").value(1))
                .andExpect(jsonPath("$.pricePerPassenger").isEmpty());
        entities.flush();
        entities.clear();
        Departures.trip(jdbc, trip);
        mvc.perform(post("/api/trips/{id}/complete", trip).with(DRIVER).with(csrf())).andExpect(status().isOk());
        var fee = jdbc.queryForMap("""
                select order_amount, amount from balance_operations
                where order_type = 'PASSENGER' and type = 'COMMISSION' and order_id = ?
                """, UUID.fromString(request));
        assertEquals(new BigDecimal("875.00"), fee.get("order_amount"));
        assertEquals(new BigDecimal("-87.50"), fee.get("amount"));
    }

    @Test
    void passengerBooksSeatAndDriverConfirmsIt() throws Exception {
        OffsetDateTime departure = OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(1)
                .withHour(9).withMinute(0).truncatedTo(ChronoUnit.MINUTES);

        // 1. Водитель публикует поездку, она находится в поиске
        String trip = id(mvc.perform(post("/api/trips").with(DRIVER).with(csrf()).contentType("application/json")
                        .content("""
                                {"from":%s,"to":%s,"departureAt":"%s","offeredSeats":3,"pricePerPassenger":800,
                                 "allowsParcels":false,"allowsBaggage":true,"contactMethod":"CALL"}"""
                                .formatted(BISHKEK, KARAKOL, departure)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.availableSeats").value(3)));
        mvc.perform(get("/api/trips").param("fromLocalityKey", "kg:bishkek").param("toLocalityKey", "kg:karakol")
                        .param("date", departure.toLocalDate().toString()).param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", hasItem(trip)));

        // 2. Пассажир просит место, водитель видит заявку и получает уведомление
        String request = id(mvc.perform(post("/api/trips/{id}/passenger-requests", trip).with(PASSENGER).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING")));
        mvc.perform(get("/api/trips/{id}/passenger-requests", trip).with(DRIVER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == '%s')].status".formatted(request), hasItem("PENDING")));
        notificationsOf(DRIVER).andExpect(jsonPath(typesFor(request), hasItem("REQUEST_RECEIVED")));

        // До подтверждения контакты и чат закрыты, место не занято
        mvc.perform(get("/api/passenger-requests/{id}/contacts", request).with(PASSENGER))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("contacts_unavailable"));
        mvc.perform(get("/api/chats/PASSENGER/{id}", request).with(PASSENGER))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("chat_not_available"));
        mvc.perform(get("/api/trips/{id}", trip)).andExpect(jsonPath("$.availableSeats").value(3));

        // Подтвердить может только водитель этой поездки
        mvc.perform(post("/api/passenger-requests/{id}/confirm", request).with(PASSENGER).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/passenger-requests/{id}/confirm", request).with(STRANGER).with(csrf()))
                .andExpect(status().isNotFound());

        // 3. Водитель подтверждает заявку
        mvc.perform(post("/api/passenger-requests/{id}/confirm", request).with(DRIVER).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.agreedPrice").value("800.00"));

        // 4. Пассажир видит подтверждение, уведомление, контакты водителя и открытый чат
        mvc.perform(get("/api/my/passenger-requests").with(PASSENGER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.id == '%s')].status".formatted(request), hasItem("CONFIRMED")));
        notificationsOf(PASSENGER).andExpect(jsonPath(typesFor(request), hasItem("REQUEST_ACCEPTED")));
        mvc.perform(get("/api/passenger-requests/{id}/contacts", request).with(PASSENGER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driver.phone").value(DRIVER_PHONE));
        mvc.perform(get("/api/chats/PASSENGER/{id}", request).with(PASSENGER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canSend").value(true));
        mvc.perform(post("/api/chats/PASSENGER/{id}/messages", request).with(PASSENGER).with(csrf())
                        .contentType("application/json")
                        .content("{\"clientMessageId\":\"%s\",\"text\":\"Где встречаемся?\"}".formatted(UUID.randomUUID())))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", request).with(DRIVER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].text", hasItem("Где встречаемся?")));

        // 5. Водитель видит подтверждённую заявку, в поездке осталось 2 места
        mvc.perform(get("/api/trips/{id}/passenger-requests", trip).with(DRIVER))
                .andExpect(jsonPath("$.items[?(@.id == '%s')].status".formatted(request), hasItem("CONFIRMED")));
        mvc.perform(get("/api/trips/{id}", trip)).andExpect(jsonPath("$.availableSeats").value(2));

        // 6. Повторное подтверждение ничего не меняет, посторонний не видит контакты
        mvc.perform(post("/api/passenger-requests/{id}/confirm", request).with(DRIVER).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        mvc.perform(get("/api/trips/{id}", trip)).andExpect(jsonPath("$.availableSeats").value(2));
        notificationsOf(PASSENGER).andExpect(jsonPath("$.items[?(@.targetId == '%s' && @.type == 'REQUEST_ACCEPTED')]"
                .formatted(request), hasSize(1)));
        mvc.perform(get("/api/passenger-requests/{id}/contacts", request).with(STRANGER))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", request).with(STRANGER))
                .andExpect(status().isNotFound());
    }

    private ResultActions notificationsOf(RequestPostProcessor account) throws Exception {
        // Тест идёт в одной транзакции, а лента читает представление notification_inbox.
        // Между настоящими запросами это делает коммит, здесь записываем изменения и сбрасываем кэш сами.
        entities.flush();
        entities.clear();
        return mvc.perform(get("/api/notifications").param("size", "50").with(account)).andExpect(status().isOk());
    }

    private static String typesFor(String target) {
        return "$.items[?(@.targetId == '%s')].type".formatted(target);
    }

    private static String id(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
    }
}
