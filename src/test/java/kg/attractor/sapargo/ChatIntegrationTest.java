package kg.attractor.sapargo;

import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.RideRequest;
import kg.attractor.sapargo.models.Trip;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.RideRequestRepository;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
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
class ChatIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired TripRepository trips;
    @Autowired RideRequestRepository rideRequests;
    @Autowired JdbcTemplate jdbc;
    @Autowired kg.attractor.sapargo.service.impl.TransportNotificationExpiryService expiry;

    private final List<UUID> testUsers = new ArrayList<>();
    private final String routeKey = "chat-test:" + UUID.randomUUID();
    private final OffsetDateTime departure = OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(2).withNano(0);

    @AfterEach
    void cleanup() {
        for (UUID id : testUsers) {
            jdbc.update("delete from chat_conversations where customer_id = ? or driver_id = ?", id, id);
            jdbc.update("delete from complaints where author_id = ? or subject_id = ?", id, id);
            jdbc.update("delete from chat_auto_replies where user_id = ?", id);
            jdbc.update("delete from notifications where recipient_id = ?", id);
            jdbc.update("delete from admin_actions where admin_id = ?", id);
            jdbc.update("delete from user_restrictions where user_id = ? or created_by_id = ? or lifted_by_id = ?", id, id, id);
        }
        for (UUID id : testUsers) {
            jdbc.update("delete from passenger_requests where passenger_id = ?", id);
            jdbc.update("delete from ride_offers where driver_id = ?", id);
        }
        for (UUID id : testUsers) {
            jdbc.update("delete from ride_requests where passenger_id = ?", id);
            jdbc.update("delete from trips where driver_id = ?", id);
            jdbc.update("delete from vehicles where owner_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    @Test
    void chatIsClosedBeforeAcceptance() throws Exception {
        User driver = driver("Водитель", VehicleType.CAR);
        User passenger = account("Пассажир", RoleName.CLIENT);
        String request = requestSeat(trip(driver), passenger);

        send(passenger, "PASSENGER", request, UUID.randomUUID(), "Здравствуйте")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("chat_not_available"));
        send(driver, "PASSENGER", request, UUID.randomUUID(), "Здравствуйте")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("chat_not_available"));
        mvc.perform(get("/api/chats/PASSENGER/{id}", request).with(as(passenger)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("chat_not_available"));
        mvc.perform(get("/api/chats").with(as(passenger)))
                .andExpect(jsonPath("$.items[*].orderId", not(hasItem(request))));
        assertEquals(0L, jdbc.queryForObject("select count(*) from chat_conversations where order_id = ?::uuid",
                Long.class, request));
    }

    @Test
    void expiryNotifiesOnceAndCannotOverwriteAnAcceptedRequest() throws Exception {
        User driver = driver("Водитель", VehicleType.CAR);
        User passenger = account("Пассажир", RoleName.CLIENT);
        User other = account("Другой пассажир", RoleName.CLIENT);
        Trip trip = trip(driver);
        String pending = requestSeat(trip, passenger);
        String accepted = confirmed(trip, driver, other);
        jdbc.update("update trips set departure_at = now() - interval '1 hour' where id = ?", trip.getId());
        expiry.closeExpired();
        expiry.closeExpired();
        assertEquals("CLOSED", jdbc.queryForObject("select status from passenger_requests where id = ?::uuid",
                String.class, pending));
        assertEquals("CONFIRMED", jdbc.queryForObject("select status from passenger_requests where id = ?::uuid",
                String.class, accepted));
        assertEquals(1L, jdbc.queryForObject("select count(*) from notifications where target_id = ?::uuid and type = 'REQUEST_CLOSED'",
                Long.class, pending));
        assertEquals(0L, jdbc.queryForObject("select count(*) from notifications where target_id = ?::uuid and type = 'REQUEST_CLOSED'",
                Long.class, accepted));
    }

    @Test
    void eachPassengerHasPrivateChatWithDriver() throws Exception {
        User driver = driver("Водитель", VehicleType.CAR);
        User first = account("Первый", RoleName.CLIENT);
        User second = account("Второй", RoleName.CLIENT);
        User outsider = account("Чужой", RoleName.CLIENT);
        Trip trip = trip(driver);
        String firstRequest = confirmed(trip, driver, first);
        String secondRequest = confirmed(trip, driver, second);

        send(first, "PASSENGER", firstRequest, UUID.randomUUID(), "  Где встречаемся?  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.text").value("Где встречаемся?"))
                .andExpect(jsonPath("$.senderRole").value("CUSTOMER"))
                .andExpect(jsonPath("$.mine").value(true));
        send(driver, "PASSENGER", firstRequest, UUID.randomUUID(), "У ТЦ в 8:50")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.senderRole").value("DRIVER"));

        for (User stranger : List.of(second, outsider)) {
            mvc.perform(get("/api/chats/PASSENGER/{id}/messages", firstRequest).with(as(stranger)))
                    .andExpect(status().isNotFound());
            send(stranger, "PASSENGER", firstRequest, UUID.randomUUID(), "Привет")
                    .andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", secondRequest).with(as(second)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(0));

        mvc.perform(get("/api/chats").with(as(driver)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].orderId").value(firstRequest))
                .andExpect(jsonPath("$.items[0].interlocutor.name").value("Первый"))
                .andExpect(jsonPath("$.items[0].lastMessage.text").value("У ТЦ в 8:50"))
                .andExpect(jsonPath("$.items[0].lastMessage.mine").value(true))
                .andExpect(jsonPath("$.items[0].unreadCount").value(0))
                .andExpect(jsonPath("$.items[1].orderId").value(secondRequest))
                .andExpect(jsonPath("$.items[1].lastMessage").isEmpty())
                .andExpect(jsonPath("$.items[1].canSend").value(true));
        mvc.perform(get("/api/chats").with(as(first)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].myRole").value("CUSTOMER"))
                .andExpect(jsonPath("$.items[0].unreadCount").value(1));
        mvc.perform(get("/api/chats").with(as(second)))
                .andExpect(jsonPath("$.items[0].orderId").value(secondRequest))
                .andExpect(jsonPath("$.items[0].lastMessage").isEmpty());
    }

    @Test
    void repeatedSendDoesNotDuplicateAndTextIsValidated() throws Exception {
        User driver = driver("Водитель", VehicleType.CAR);
        User passenger = account("Пассажир", RoleName.CLIENT);
        String request = confirmed(trip(driver), driver, passenger);
        UUID clientId = UUID.randomUUID();

        long first = id(send(passenger, "PASSENGER", request, clientId, "Еду с сумкой").andExpect(status().isCreated()));
        long repeated = id(send(passenger, "PASSENGER", request, clientId, "Еду с сумкой").andExpect(status().isOk()));
        assertEquals(first, repeated);
        assertEquals(1L, jdbc.queryForObject("select count(*) from chat_messages where id = ?", Long.class, first));

        send(passenger, "PASSENGER", request, UUID.randomUUID(), "   \n  ")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.text").value("required"));
        send(passenger, "PASSENGER", request, UUID.randomUUID(), "я".repeat(2001))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.text").value("invalid_length"));
        send(passenger, "PASSENGER", request, UUID.randomUUID(), "я".repeat(2000)).andExpect(status().isCreated());
        mvc.perform(post("/api/chats/PASSENGER/{id}/messages", request).with(csrf()).with(as(passenger))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"Без идентификатора\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.clientMessageId").value("required"));
    }

    @Test
    void historyPagesAreStableAndReadStateIsKept() throws Exception {
        User driver = driver("Водитель", VehicleType.CAR);
        User passenger = account("Пассажир", RoleName.CLIENT);
        String request = confirmed(trip(driver), driver, passenger);
        List<Long> ids = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            ids.add(id(send(passenger, "PASSENGER", request, UUID.randomUUID(), "Сообщение " + i)));
        }

        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", request).param("limit", "2").with(as(driver)))
                .andExpect(jsonPath("$.items[0].id").value(ids.get(3)))
                .andExpect(jsonPath("$.items[1].id").value(ids.get(4)))
                .andExpect(jsonPath("$.hasMore").value(true));
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", request).param("limit", "2")
                        .param("before", ids.get(3).toString()).with(as(driver)))
                .andExpect(jsonPath("$.items[0].text").value("Сообщение 2"))
                .andExpect(jsonPath("$.items[1].text").value("Сообщение 3"))
                .andExpect(jsonPath("$.hasMore").value(true));
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", request).param("limit", "2")
                        .param("before", ids.get(1).toString()).with(as(driver)))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].text").value("Сообщение 1"))
                .andExpect(jsonPath("$.hasMore").value(false));
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", request)
                        .param("after", ids.get(2).toString()).with(as(driver)))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].text").value("Сообщение 4"))
                .andExpect(jsonPath("$.items[0].mine").value(false))
                .andExpect(jsonPath("$.items[0].clientMessageId").isEmpty())
                .andExpect(jsonPath("$.hasMore").value(false));
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", request).param("before", "5").param("after", "1")
                .with(as(driver))).andExpect(status().isBadRequest());

        mvc.perform(get("/api/chats/unread-count").with(as(driver))).andExpect(jsonPath("$.count").value(5));
        mvc.perform(get("/api/chats").with(as(driver))).andExpect(jsonPath("$.items[0].unreadCount").value(5));
        mvc.perform(get("/api/chats/unread-count").with(as(driver))).andExpect(jsonPath("$.count").value(5));
        mvc.perform(get("/api/chats/unread-count").with(as(passenger))).andExpect(jsonPath("$.count").value(0));

        read(driver, request, ids.get(2)).andExpect(jsonPath("$.lastReadMessageId").value(ids.get(2)))
                .andExpect(jsonPath("$.unreadCount").value(2));
        read(driver, request, ids.get(0)).andExpect(jsonPath("$.lastReadMessageId").value(ids.get(2)));
        read(driver, request, ids.get(4) + 1000).andExpect(jsonPath("$.lastReadMessageId").value(ids.get(4)))
                .andExpect(jsonPath("$.unreadCount").value(0));
        mvc.perform(get("/api/chats/PASSENGER/{id}", request).with(as(driver)))
                .andExpect(jsonPath("$.lastMessageId").value(ids.get(4)))
                .andExpect(jsonPath("$.lastReadMessageId").value(ids.get(4)))
                .andExpect(jsonPath("$.unreadCount").value(0))
                .andExpect(jsonPath("$.interlocutor.name").value("Пассажир"))
                .andExpect(jsonPath("$.conditions.price").value("700.00"));
        mvc.perform(get("/api/chats/unread-count").with(as(driver))).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void senderSeesWhenInterlocutorReadMessages() throws Exception {
        User driver = driver("Водитель", VehicleType.CAR);
        User passenger = account("Пассажир", RoleName.CLIENT);
        String request = confirmed(trip(driver), driver, passenger);
        long first = id(send(passenger, "PASSENGER", request, UUID.randomUUID(), "Здравствуйте"));
        long second = id(send(passenger, "PASSENGER", request, UUID.randomUUID(), "Во сколько выезд?"));

        mvc.perform(get("/api/chats/PASSENGER/{id}", request).with(as(passenger)))
                .andExpect(jsonPath("$.interlocutorLastReadMessageId").value(0));
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", request).with(as(passenger)))
                .andExpect(jsonPath("$.items[1].createdAt").isNotEmpty())
                .andExpect(jsonPath("$.interlocutorLastReadMessageId").value(0));
        mvc.perform(get("/api/chats/PASSENGER/{id}", request).with(as(passenger)))
                .andExpect(jsonPath("$.interlocutorLastReadMessageId").value(0));

        read(driver, request, first);
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", request)
                        .param("after", String.valueOf(second)).with(as(passenger)))
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.interlocutorLastReadMessageId").value(first));

        read(driver, request, second);
        mvc.perform(get("/api/chats/PASSENGER/{id}", request).with(as(passenger)))
                .andExpect(jsonPath("$.interlocutorLastReadMessageId").value(second));
        mvc.perform(get("/api/chats/PASSENGER/{id}", request).with(as(driver)))
                .andExpect(jsonPath("$.lastReadMessageId").value(second));

        long answer = id(send(driver, "PASSENGER", request, UUID.randomUUID(), "В 9:00"));
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", request).with(as(driver)))
                .andExpect(jsonPath("$.interlocutorLastReadMessageId").value(second));
        mvc.perform(get("/api/chats/PASSENGER/{id}", request).with(as(driver)))
                .andExpect(jsonPath("$.interlocutorLastReadMessageId").value(second));
        read(passenger, request, answer);
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", request).with(as(driver)))
                .andExpect(jsonPath("$.interlocutorLastReadMessageId").value(answer));
    }

    @Test
    void sendingIsClosedAfterCompletionOrCancellationButHistoryRemains() throws Exception {
        User driver = driver("Водитель", VehicleType.CAR);
        User first = account("Первый", RoleName.CLIENT);
        User second = account("Второй", RoleName.CLIENT);
        Trip trip = trip(driver);
        String completed = confirmed(trip, driver, first);
        String cancelled = confirmed(trip, driver, second);
        send(first, "PASSENGER", completed, UUID.randomUUID(), "До встречи").andExpect(status().isCreated());
        send(second, "PASSENGER", cancelled, UUID.randomUUID(), "Возможно, отменю").andExpect(status().isCreated());

        mvc.perform(post("/api/passenger-requests/{id}/cancel", cancelled).with(csrf()).with(as(second)))
                .andExpect(status().isOk());
        send(second, "PASSENGER", cancelled, UUID.randomUUID(), "Ещё вопрос")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("chat_closed"));
        send(driver, "PASSENGER", cancelled, UUID.randomUUID(), "Жаль")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("chat_closed"));

        Departures.trip(jdbc, trip.getId());
        mvc.perform(post("/api/trips/{id}/complete", trip.getId()).with(csrf()).with(as(driver)))
                .andExpect(status().isOk());
        send(first, "PASSENGER", completed, UUID.randomUUID(), "Спасибо")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("chat_closed"));

        mvc.perform(get("/api/chats/PASSENGER/{id}", completed).with(as(first)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canSend").value(false))
                .andExpect(jsonPath("$.orderStatus").value("COMPLETED"));
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", cancelled).with(as(second)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].text").value("Возможно, отменю"));
        mvc.perform(get("/api/chats").with(as(driver)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].canSend").value(false))
                .andExpect(jsonPath("$.items[1].canSend").value(false));
    }

    @Test
    void rideChatWorksForRestrictedDriverAndAdminViewIsLogged() throws Exception {
        User admin = account("Админ", RoleName.ADMIN);
        User passenger = account("Пассажир", RoleName.CLIENT);
        User driver = driver("Водитель", VehicleType.MINIVAN);
        RideRequest ride = ride(passenger);
        String offer = text(mvc.perform(post("/api/ride-requests/{id}/offers", ride.getId()).with(csrf()).with(as(driver))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"price\":\"700\",\"comment\":null}"))
                .andExpect(status().isCreated()), "id");
        String rideId = ride.getId().toString();
        send(driver, "RIDE", rideId, UUID.randomUUID(), "Заберу вас").andExpect(status().isNotFound());
        mvc.perform(post("/api/ride-offers/{id}/accept", offer).with(csrf()).with(as(passenger)))
                .andExpect(status().isOk());

        mvc.perform(post("/api/admin/users/{id}/restrictions", driver.getId()).with(csrf()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"ACTIONS\",\"reason\":\"Проверка\",\"permanent\":true}"))
                .andExpect(status().isCreated());
        send(driver, "RIDE", rideId, UUID.randomUUID(), "Заберу вас").andExpect(status().isCreated());
        send(passenger, "RIDE", rideId, UUID.randomUUID(), "Жду").andExpect(status().isCreated());
        send(admin, "RIDE", rideId, UUID.randomUUID(), "Я администратор").andExpect(status().isNotFound());

        mvc.perform(get("/api/admin/orders/RIDE/{id}/chat", rideId).with(as(admin)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.reason").value("required"));
        mvc.perform(get("/api/admin/orders/RIDE/{id}/chat", rideId).param("reason", "Жалоба пассажира")
                        .with(as(passenger)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/orders/RIDE/{id}/chat", rideId).param("reason", "Жалоба пассажира")
                        .with(as(admin)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("complaint_review_required"));
        String complaint = text(mvc.perform(post("/api/complaints").with(csrf()).with(as(passenger))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(java.util.Map.of("orderType", "RIDE", "orderId", rideId,
                                "reason", "BEHAVIOR", "description", "Проверка переписки"))))
                .andExpect(status().isCreated()), "id");
        mvc.perform(get("/api/admin/orders/RIDE/{id}/chat", rideId).param("reason", "Жалоба пассажира")
                        .with(as(admin)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/complaints/{id}/review", complaint).with(csrf()).with(as(admin)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/orders/RIDE/{id}/chat", rideId).param("reason", "Жалоба пассажира")
                        .with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].senderRole").value("DRIVER"))
                .andExpect(jsonPath("$.items[0].mine").value(false))
                .andExpect(jsonPath("$.customer.name").value("Пассажир"))
                .andExpect(jsonPath("$.driver.name").value("Водитель"));

        mvc.perform(get("/api/chats/unread-count").with(as(passenger))).andExpect(jsonPath("$.count").value(0));
        mvc.perform(get("/api/chats/unread-count").with(as(driver))).andExpect(jsonPath("$.count").value(1));
        assertEquals(1L, jdbc.queryForObject("""
                select count(*) from admin_actions
                where action = 'CHAT_VIEWED' and target_kind = 'RIDE' and target_id = ? and admin_id = ?
                  and reason = 'Жалоба пассажира'
                """, Long.class, ride.getId(), admin.getId()));

        mvc.perform(post("/api/admin/complaints/{id}/close", complaint).with(csrf()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"result\":\"REJECTED\",\"explanation\":\"Нарушений нет\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/orders/RIDE/{id}/chat", rideId).param("reason", "Повторный просмотр")
                        .with(as(admin)))
                .andExpect(status().isForbidden());

        Departures.ride(jdbc, rideId);
        mvc.perform(post("/api/ride-requests/{id}/complete", rideId).with(csrf()).with(as(driver)))
                .andExpect(status().isOk());
        send(passenger, "RIDE", rideId, UUID.randomUUID(), "Спасибо")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("chat_closed"));
    }

    @Test
    void autoReplyIsSentOnceAndMarkedAsAutomatic() throws Exception {
        User driver = driver("Водитель", VehicleType.CAR);
        User first = account("Первый", RoleName.CLIENT);
        User second = account("Второй", RoleName.CLIENT);
        Trip trip = trip(driver);
        String firstRequest = confirmed(trip, driver, first);
        String secondRequest = confirmed(trip, driver, second);

        mvc.perform(get("/api/chats/auto-reply").with(as(driver)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.text").value(""));
        autoReply(driver, "{\"enabled\":true,\"text\":\"   \"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.text").value("required"));
        autoReply(driver, "{\"enabled\":true,\"text\":\"%s\"}".formatted("я".repeat(501)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.text").value("invalid_length"));
        autoReply(driver, "{\"enabled\":true,\"text\":\"  Я в дороге, отвечу позже  \"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.text").value("Я в дороге, отвечу позже"));
        mvc.perform(get("/api/chats/auto-reply").with(as(driver)))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.text").value("Я в дороге, отвечу позже"));

        send(first, "PASSENGER", firstRequest, UUID.randomUUID(), "Здравствуйте").andExpect(status().isCreated());
        send(first, "PASSENGER", firstRequest, UUID.randomUUID(), "Вы на связи?").andExpect(status().isCreated());
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", firstRequest).with(as(first)))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].automatic").value(false))
                .andExpect(jsonPath("$.items[1].text").value("Я в дороге, отвечу позже"))
                .andExpect(jsonPath("$.items[1].automatic").value(true))
                .andExpect(jsonPath("$.items[1].senderRole").value("DRIVER"))
                .andExpect(jsonPath("$.items[1].mine").value(false))
                .andExpect(jsonPath("$.items[2].text").value("Вы на связи?"));
        assertEquals(1L, jdbc.queryForObject("""
                select count(*) from chat_messages m join chat_conversations c on c.id = m.conversation_id
                where c.order_id = ?::uuid and m.automatic
                """, Long.class, firstRequest));

        mvc.perform(get("/api/chats/unread-count").with(as(driver)))
                .andExpect(jsonPath("$.count").value(2)).andExpect(jsonPath("$.dialogs").value(1));
        mvc.perform(get("/api/chats").with(as(first)))
                .andExpect(jsonPath("$.items[0].lastMessage.automatic").value(false))
                .andExpect(jsonPath("$.items[0].lastActivityAt").isNotEmpty())
                .andExpect(jsonPath("$.items[0].unreadCount").value(0));

        send(driver, "PASSENGER", secondRequest, UUID.randomUUID(), "Выезжаю в 9").andExpect(status().isCreated());
        send(second, "PASSENGER", secondRequest, UUID.randomUUID(), "Хорошо").andExpect(status().isCreated());
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", secondRequest).with(as(second)))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[1].automatic").value(false));
        mvc.perform(get("/api/chats/unread-count").with(as(driver)))
                .andExpect(jsonPath("$.count").value(3)).andExpect(jsonPath("$.dialogs").value(2));

        autoReply(driver, "{\"enabled\":false,\"text\":\"\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        autoReply(first, "{\"enabled\":true,\"text\":\"Скоро отвечу\"}").andExpect(status().isOk());
        send(driver, "PASSENGER", firstRequest, UUID.randomUUID(), "Уже еду").andExpect(status().isCreated());
        mvc.perform(get("/api/chats/PASSENGER/{id}/messages", firstRequest).with(as(driver)))
                .andExpect(jsonPath("$.items.length()").value(4))
                .andExpect(jsonPath("$.items[3].automatic").value(false));
    }

    private ResultActions autoReply(User user, String body) throws Exception {
        return mvc.perform(put("/api/chats/auto-reply").with(csrf()).with(as(user))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions send(User user, String type, String orderId, UUID clientId, String text) throws Exception {
        String body = mapper.writeValueAsString(java.util.Map.of("clientMessageId", clientId.toString(), "text", text));
        return mvc.perform(post("/api/chats/{type}/{id}/messages", type, orderId).with(csrf()).with(as(user))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions read(User user, String orderId, long messageId) throws Exception {
        return mvc.perform(post("/api/chats/PASSENGER/{id}/read", orderId).with(csrf()).with(as(user))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"lastMessageId\":" + messageId + "}"))
                .andExpect(status().isOk());
    }

    private String requestSeat(Trip trip, User passenger) throws Exception {
        return text(mvc.perform(post("/api/trips/{id}/passenger-requests", trip.getId()).with(csrf()).with(as(passenger)))
                .andExpect(status().isCreated()), "id");
    }

    private String confirmed(Trip trip, User driver, User passenger) throws Exception {
        String request = requestSeat(trip, passenger);
        mvc.perform(post("/api/passenger-requests/{id}/confirm", request).with(csrf()).with(as(driver)))
                .andExpect(status().isOk());
        return request;
    }

    private long id(ResultActions result) throws Exception {
        return json(result).get("id").asLong();
    }

    private String text(ResultActions result, String field) throws Exception {
        return json(result).get(field).asText();
    }

    private JsonNode json(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static RequestPostProcessor as(User user) {
        boolean admin = user.getRoles().stream().anyMatch(role -> role.getRoleName() == RoleName.ADMIN);
        return admin ? user(user.getEmail()).roles("ADMIN") : user(user.getEmail());
    }

    private Trip trip(User driver) {
        Trip trip = new Trip();
        trip.setDriver(driver);
        trip.setVehicle(vehicles.findByOwner_Id(driver.getId()).orElseThrow());
        trip.setFrom(location("from"));
        trip.setTo(location("to"));
        trip.setDepartureAt(departure);
        trip.setOfferedSeats(3);
        trip.setAllowsParcels(true);
        trip.setPricePerPassenger(new BigDecimal("700.00"));
        return trips.saveAndFlush(trip);
    }

    private RideRequest ride(User passenger) {
        RideRequest ride = new RideRequest();
        ride.setPassenger(passenger);
        ride.setFrom(location("from"));
        ride.setTo(location("to"));
        ride.setDepartureAt(departure);
        ride.setPassengers(1);
        ride.setBaggage(false);
        ride.setContactMethod(ContactMethod.CALL);
        return rideRequests.saveAndFlush(ride);
    }

    private User driver(String name, VehicleType type) {
        User user = account(name, RoleName.DRIVER);
        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(user);
        vehicle.setType(type);
        vehicle.setBrand("Toyota");
        vehicle.setModel("Hiace");
        vehicle.setColor("White");
        vehicle.setLicensePlate("C" + UUID.randomUUID().toString().substring(0, 8));
        vehicle.setPassengerCapacity(4);
        vehicles.saveAndFlush(vehicle);
        return user;
    }

    private User account(String name, RoleName extraRole) {
        User user = new User();
        user.setName(name);
        user.setEmail("chat-test-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone("+996700123456");
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        if (extraRole != RoleName.CLIENT) user.addRole(roles.findByRoleName(extraRole).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        return user;
    }

    private Location location(String side) {
        Location location = new Location();
        location.setLabel(side.equals("from") ? "Бишкек" : "Нарын");
        location.setLatitude(new BigDecimal("42.8700000"));
        location.setLongitude(new BigDecimal("74.5900000"));
        location.setLocalityKey(routeKey + ":" + side);
        location.setLocalityName(location.getLabel());
        return location;
    }
}
