package kg.attractor.sapargo;

import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.Notification;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.models.enums.NotificationType;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.NotificationRepository;
import kg.attractor.sapargo.repository.RoleRepository;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class NotificationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired CargoRequestRepository cargoRequests;
    @Autowired NotificationRepository notifications;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();
    private final String routeKey = "notify-test:" + UUID.randomUUID();

    @AfterEach
    void cleanup() {
        for (UUID id : testUsers) {
            jdbc.update("delete from cargo_offers where cargo_request_id in (select id from cargo_requests where client_id = ?)", id);
            jdbc.update("delete from cargo_requests where client_id = ?", id);
        }
        for (UUID id : testUsers) {
            jdbc.update("delete from vehicles where owner_id = ?", id);
            jdbc.update("delete from user_roles where user_id = ?", id);
            jdbc.update("delete from balance_operations where driver_id = ?", id);
            jdbc.update("delete from driver_balances where driver_id = ?", id);
            jdbc.update("delete from users where id = ?", id);
        }
    }

    @Test
    void filtersAndReadAllCoverEveryPageAndOnlyTheCurrentRecipient() throws Exception {
        User recipient = account("Получатель", false);
        User other = account("Другой получатель", false);
        for (int i = 0; i < 45; i++) {
            var type = switch (i % 3) {
                case 0 -> NotificationType.REQUEST_RECEIVED;
                case 1 -> NotificationType.OFFER_RECEIVED;
                default -> NotificationType.ORDER_COMPLETED;
            };
            notice(recipient, type, null);
        }
        OffsetDateTime alreadyRead = OffsetDateTime.now().minusDays(1).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        Notification read = notice(recipient, NotificationType.REQUEST_ACCEPTED, alreadyRead);
        Notification foreign = notice(other, NotificationType.REQUEST_RECEIVED, null);

        mvc.perform(get("/api/notifications").with(user(recipient.getEmail()))
                        .param("category", "REQUESTS").param("size", "5").param("page", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(16))
                .andExpect(jsonPath("$.items.length()").value(5));
        mvc.perform(get("/api/notifications/summary").with(user(recipient.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.counts.ALL").value(46))
                .andExpect(jsonPath("$.counts.REQUESTS").value(16))
                .andExpect(jsonPath("$.counts.OFFERS").value(15))
                .andExpect(jsonPath("$.counts.TRANSPORT").value(15))
                .andExpect(jsonPath("$.unreadCount").value(45));
        mvc.perform(post("/api/notifications/read-all").with(user(recipient.getEmail())).with(csrf()))
                .andExpect(status().isNoContent());
        count(recipient, 0);
        count(other, 1);
        assertEquals(alreadyRead.toInstant(),
                notifications.findById(read.getId()).orElseThrow().getReadAt().toInstant());
        assertEquals(null, notifications.findById(foreign.getId()).orElseThrow().getReadAt());
        OffsetDateTime firstReadAt = notifications.findAll().stream()
                .filter(n -> n.getRecipient().getId().equals(recipient.getId()) && !n.getId().equals(read.getId()))
                .findFirst().orElseThrow().getReadAt();
        mvc.perform(post("/api/notifications/read-all").with(user(recipient.getEmail())).with(csrf()))
                .andExpect(status().isNoContent());
        assertEquals(45L, notifications.findAll().stream()
                .filter(n -> n.getRecipient().getId().equals(recipient.getId()) && firstReadAt.equals(n.getReadAt())).count());
        notice(recipient, NotificationType.REQUEST_RECEIVED, null);
        count(recipient, 1);
    }

    private Notification notice(User recipient, NotificationType type, OffsetDateTime readAt) {
        Notification notification = new Notification();
        notification.setRecipient(recipient);
        notification.setType(type);
        notification.setTargetType("TRIP");
        notification.setTargetId(UUID.randomUUID());
        notification.setEventKey(UUID.randomUUID().toString());
        notification.setLink("/details.html?type=trip&id=" + notification.getTargetId());
        notification.setReadAt(readAt);
        return notifications.saveAndFlush(notification);
    }

    @Test
    void scopedInboxKeepsOlderPendingActionsUntilTheOfferIsDecided() throws Exception {
        User recipient = driver("Клиент и водитель", VehicleType.PORTER);
        User carrier = driver("Перевозчик", VehicleType.PORTER);
        CargoRequest cargo = cargo(recipient);
        String offerId = id(offer(carrier, cargo, "2800").andExpect(status().isCreated()));
        for (int i = 0; i < 21; i++) notice(recipient, NotificationType.ORDER_COMPLETED, null);
        Notification driverNotice = notice(recipient, NotificationType.OFFER_ACCEPTED, null);
        var recipientAuth = user(recipient.getEmail());

        mvc.perform(get("/api/notifications").with(recipientAuth).param("role", "CLIENT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(22))
                .andExpect(jsonPath("$.items[?(@.type == 'CARGO_OFFER_RECEIVED')]").isEmpty());
        mvc.perform(get("/api/notifications").with(recipientAuth).param("role", "DRIVER"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(driverNotice.getId().toString()));
        mvc.perform(get("/api/notifications/summary").with(recipientAuth).param("role", "CLIENT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.counts.ALL").value(22))
                .andExpect(jsonPath("$.counts.OFFERS").value(1))
                .andExpect(jsonPath("$.unreadCount").value(22));

        var actions = get("/api/notifications/actions").with(recipientAuth)
                .param("role", "CLIENT").param("category", "OFFERS");
        mvc.perform(actions)
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].read").value(false))
                .andExpect(jsonPath("$[0].requestKind").value("CARGO"))
                .andExpect(jsonPath("$[0].publicId").isNotEmpty())
                .andExpect(jsonPath("$[0].cargoOfferId").value(offerId));
        mvc.perform(post("/api/notifications/{id}/read", driverNotice.getId()).with(csrf())
                        .with(recipientAuth).param("role", "CLIENT"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/notifications/read-all").with(csrf()).with(recipientAuth).param("role", "CLIENT"))
                .andExpect(status().isNoContent());
        mvc.perform(actions).andExpect(jsonPath("$[0].read").value(true));
        mvc.perform(get("/api/notifications/unread-count").with(recipientAuth).param("role", "DRIVER"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));

        accept(recipient, offerId).andExpect(status().isOk());
        mvc.perform(actions).andExpect(jsonPath("$.length()").value(0));

        String anotherOffer = id(offer(carrier, cargo(recipient), "2800").andExpect(status().isCreated()));
        mvc.perform(actions).andExpect(jsonPath("$[0].read").value(false));
        mvc.perform(post("/api/cargo-offers/{id}/withdraw", anotherOffer).with(csrf()).with(user(carrier.getEmail())))
                .andExpect(status().isOk());
        mvc.perform(actions).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/notifications").with(recipientAuth).param("role", "CLIENT").param("category", "OFFERS"))
                .andExpect(jsonPath("$.items[0].cargoOfferId").value(anotherOffer))
                .andExpect(jsonPath("$.items[0].read").value(false));
    }

    @Test
    void offersAndSelectionNotifyTheRightPeopleOnce() throws Exception {
        User client = account("Клиент", false);
        CargoRequest cargo = cargo(client);
        User chosen = driver("Водитель 1", VehicleType.PORTER);
        User other = driver("Водитель 2", VehicleType.PORTER);
        User third = driver("Водитель 3", VehicleType.PORTER);
        User gazelle = driver("Газель", VehicleType.GAZELLE);

        String chosenOffer = id(offer(chosen, cargo, "2800").andExpect(status().isCreated()));
        count(client, 1);
        count(chosen, 0);

        offer(chosen, cargo, "2500").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("duplicate_offer"));
        offer(gazelle, cargo, "2000").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("vehicle_type_mismatch"));
        offer(client, cargo, "1000").andExpect(status().isForbidden());
        count(client, 1);

        String otherOffer = id(offer(other, cargo, "3000").andExpect(status().isCreated()));
        String thirdOffer = id(offer(third, cargo, "3200").andExpect(status().isCreated()));
        String link = "/details.html?type=cargo&id=" + cargo.getId();

        list(client)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items[*].cargoOfferId", contains(thirdOffer, otherOffer, chosenOffer)))
                .andExpect(jsonPath("$.items[0].type").value("CARGO_OFFER_RECEIVED"))
                .andExpect(jsonPath("$.items[0].driverName").value("Водитель 3"))
                .andExpect(jsonPath("$.items[0].price").value("3200.00"))
                .andExpect(jsonPath("$.items[0].cargoType").value("Мебель"))
                .andExpect(jsonPath("$.items[0].from").value("Бишкек"))
                .andExpect(jsonPath("$.items[0].to").value("Токмок"))
                .andExpect(jsonPath("$.items[0].link").value(link))
                .andExpect(jsonPath("$.items[0].read").value(false));
        count(client, 3);

        accept(client, chosenOffer).andExpect(status().isOk());
        accept(client, chosenOffer).andExpect(status().isOk());
        accept(client, otherOffer).andExpect(status().isConflict());

        list(chosen)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].type").value("CARGO_OFFER_ACCEPTED"))
                .andExpect(jsonPath("$.items[0].cargoOfferId").value(chosenOffer))
                .andExpect(jsonPath("$.items[0].link").value(link));
        list(other)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].type").value("CARGO_OFFER_NOT_SELECTED"))
                .andExpect(jsonPath("$.items[0].cargoOfferId").value(otherOffer));
        list(third)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].type").value("CARGO_OFFER_NOT_SELECTED"));
        list(gazelle).andExpect(jsonPath("$.totalElements").value(0));
        count(client, 3);
        assertEquals(6, notificationsFor(client, chosen, other, third, gazelle));
    }

    @Test
    void readingOneNotificationDecreasesCountOnceAndOnlyForOwner() throws Exception {
        User client = account("Клиент", false);
        CargoRequest cargo = cargo(client);
        User first = driver("Водитель 1", VehicleType.PORTER);
        User second = driver("Водитель 2", VehicleType.PORTER);
        offer(first, cargo, "2800").andExpect(status().isCreated());
        offer(second, cargo, "2900").andExpect(status().isCreated());

        list(client).andExpect(status().isOk());
        list(client).andExpect(status().isOk());
        count(client, 2);

        JsonNode newest = read(list(client)).get("items").get(0);
        String id = newest.get("id").asText();
        mark(first, id).andExpect(status().isNotFound());
        count(client, 2);

        String readAt = read(mark(client, id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true))).get("readAt").asText();
        count(client, 1);
        mark(client, id).andExpect(status().isOk()).andExpect(jsonPath("$.readAt").value(readAt));
        count(client, 1);
        mark(client, UUID.randomUUID().toString()).andExpect(status().isNotFound());

        list(client)
                .andExpect(jsonPath("$.items[0].id").value(id))
                .andExpect(jsonPath("$.items[0].read").value(true))
                .andExpect(jsonPath("$.items[1].read").value(false));
        assertEquals(1L, notifications.countByRecipient_IdAndReadAtIsNull(client.getId()));
        list(first).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void withdrawnAndExpiredOffersDoNotNotify() throws Exception {
        User client = account("Клиент", false);
        CargoRequest cargo = cargo(client);
        User driver = driver("Водитель", VehicleType.PORTER);
        String offerId = id(offer(driver, cargo, "2800").andExpect(status().isCreated()));
        mvc.perform(post("/api/cargo-offers/{id}/withdraw", offerId).with(csrf()).with(user(driver.getEmail())))
                .andExpect(status().isOk());
        count(client, 1);
        count(driver, 0);
    }

    private ResultActions offer(User driver, CargoRequest cargo, String price) throws Exception {
        return mvc.perform(post("/api/cargo-requests/{id}/offers", cargo.getId()).with(csrf()).with(user(driver.getEmail()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"price\":\"" + price + "\",\"comment\":\"Могу завтра\"}"));
    }

    private ResultActions accept(User client, String offerId) throws Exception {
        return mvc.perform(post("/api/cargo-offers/{id}/accept", offerId).with(csrf()).with(user(client.getEmail())));
    }

    private ResultActions list(User user) throws Exception {
        return mvc.perform(get("/api/notifications").with(user(user.getEmail())));
    }

    private ResultActions mark(User user, String id) throws Exception {
        return mvc.perform(post("/api/notifications/{id}/read", id).with(csrf()).with(user(user.getEmail())));
    }

    private void count(User user, int expected) throws Exception {
        mvc.perform(get("/api/notifications/unread-count").with(user(user.getEmail())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(expected));
    }

    private long notificationsFor(User... recipients) {
        long total = 0;
        for (User recipient : recipients) {
            total += jdbc.queryForObject("select count(*) from notifications where recipient_id = ?", Long.class, recipient.getId());
        }
        return total;
    }

    private String id(ResultActions result) throws Exception {
        return read(result).get("id").asText();
    }

    private JsonNode read(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private CargoRequest cargo(User client) {
        CargoRequest request = new CargoRequest();
        request.setClient(client);
        request.setFrom(location("Бишкек"));
        request.setTo(location("Токмок"));
        request.setDepartureAt(OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(2));
        request.setCargoType("Мебель");
        request.setVehicleType(VehicleType.PORTER);
        request.setWeightKg(new BigDecimal("150.000"));
        request.setDimensions("Диван");
        request.setBudget(new BigDecimal("2500.00"));
        return cargoRequests.saveAndFlush(request);
    }

    private User driver(String name, VehicleType type) {
        User user = account(name, true);
        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(user);
        vehicle.setType(type);
        vehicle.setBrand("Hyundai");
        vehicle.setModel("Porter");
        vehicle.setColor("White");
        vehicle.setLicensePlate("N" + UUID.randomUUID().toString().substring(0, 8));
        vehicle.setPassengerCapacity(2);
        vehicle.setLoadCapacityKg(new BigDecimal("1000.000"));
        vehicles.saveAndFlush(vehicle);
        return user;
    }

    private User account(String name, boolean driver) {
        User user = new User();
        user.setName(name);
        user.setEmail("notify-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone("+996700123456");
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        if (driver) user.addRole(roles.findByRoleName(RoleName.DRIVER).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        return user;
    }

    private Location location(String name) {
        Location location = new Location();
        location.setLabel(name);
        location.setLatitude(new BigDecimal("42.8700000"));
        location.setLongitude(new BigDecimal("74.5900000"));
        location.setLocalityKey(routeKey + ":" + name);
        location.setLocalityName(name);
        return location;
    }
}
