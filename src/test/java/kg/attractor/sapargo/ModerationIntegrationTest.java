package kg.attractor.sapargo;

import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.Vehicle;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.CargoRequestRepository;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ModerationIntegrationTest {
    private static final String PASSWORD = "moderation-test-1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired CargoRequestRepository cargoRequests;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    private final List<UUID> testUsers = new ArrayList<>();
    private final String routeKey = "moderation-test:" + UUID.randomUUID();

    @AfterEach
    void cleanup() {
        for (UUID id : testUsers) {
            jdbc.update("delete from notifications where recipient_id = ?", id);
            jdbc.update("delete from admin_actions where admin_id = ?", id);
            jdbc.update("delete from user_restrictions where user_id = ? or created_by_id = ? or lifted_by_id = ?", id, id, id);
        }
        for (UUID id : testUsers) {
            jdbc.update("""
                    delete from status_history where entity_id in (select o.id from cargo_offers o
                      join cargo_requests c on c.id = o.cargo_request_id where c.client_id = ?)
                    """, id);
            jdbc.update("delete from cargo_offers where cargo_request_id in (select id from cargo_requests where client_id = ?)", id);
            jdbc.update("delete from status_history where entity_id in (select id from cargo_requests where client_id = ?)", id);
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
    void guestsAndUsersCannotReachAdministrationApi() throws Exception {
        User client = account("Клиент", RoleName.CLIENT);
        UUID any = UUID.randomUUID();
        List<MockHttpServletRequestBuilder> requests = List.of(
                get("/api/admin/listings"),
                get("/api/admin/orders"),
                get("/api/admin/orders/CARGO/{id}", any),
                get("/api/admin/actions"),
                get("/api/admin/users/{id}/restrictions", any),
                post("/api/admin/users/{id}/restrictions", any).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(restriction("ACTIONS", "Спам", true, null)),
                post("/api/admin/restrictions/{id}/lift", any).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(reason("Ошибка")),
                post("/api/admin/listings/CARGO/{id}/remove", any).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(reason("Спам")),
                post("/api/admin/orders/CARGO/{id}/cancel", any).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(reason("Спам")));
        for (MockHttpServletRequestBuilder request : requests) {
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.with(as(client))).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("forbidden"));
        }
        assertEquals(0L, count("select count(*) from user_restrictions where user_id = ?", client.getId()));
    }

    @Test
    void actionRestrictionBlocksNewDealsButKeepsAcceptedOrders() throws Exception {
        User admin = admin();
        User client = account("Клиент", RoleName.CLIENT);
        User driver = driver("Водитель");
        User other = driver("Другой водитель");
        CargoRequest accepted = cargo(client);
        String acceptedOffer = id(offer(driver, accepted).andExpect(status().isCreated()));
        mvc.perform(post("/api/cargo-offers/{id}/accept", acceptedOffer).with(csrf()).with(as(client)))
                .andExpect(status().isOk());
        CargoRequest pending = cargo(client);
        String pendingOffer = id(offer(driver, pending).andExpect(status().isCreated()));
        CargoRequest driverOwn = cargo(driver);

        String restrictionId = id(restrict(admin, driver, restriction("ACTIONS", " Жалобы клиентов ", false,
                "\"" + OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(3).withNano(0) + "\""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.reason").value("Жалобы клиентов"))
                .andExpect(jsonPath("$.permanent").value(false))
                .andExpect(jsonPath("$.createdBy.id").value(admin.getId().toString())));
        restrict(admin, driver, restriction("ACTIONS", "Повтор", true, null))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("restriction_already_active"));
        assertEquals(1L, count("select count(*) from user_restrictions where user_id = ?", driver.getId()));

        mvc.perform(get("/api/account").with(as(driver)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restriction.type").value("ACTIONS"))
                .andExpect(jsonPath("$.restriction.reason").value("Жалобы клиентов"));
        offer(driver, cargo(client))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("account_restricted"))
                .andExpect(jsonPath("$.restriction.reason").value("Жалобы клиентов"))
                .andExpect(jsonPath("$.restriction.endsAt").exists());
        createCargo(driver).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("account_restricted"));
        mvc.perform(post("/api/cargo-offers/{id}/accept", pendingOffer).with(csrf()).with(as(client)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("counterparty_unavailable"));
        offer(other, driverOwn).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("publication_closed"));
        searchCargo().andExpect(jsonPath("$.items[*].id", not(hasItem(driverOwn.getId().toString()))));

        Departures.cargo(jdbc, accepted.getId());
        mvc.perform(post("/api/cargo-requests/{id}/complete", accepted.getId()).with(csrf()).with(as(driver)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        mvc.perform(post("/api/cargo-offers/{id}/withdraw", pendingOffer).with(csrf()).with(as(driver)))
                .andExpect(status().isOk());

        notifications(driver).andExpect(jsonPath("$.items[0].type").value("ACCOUNT_RESTRICTED"))
                .andExpect(jsonPath("$.items[0].restrictionType").value("ACTIONS"))
                .andExpect(jsonPath("$.items[0].reason").value("Жалобы клиентов"))
                .andExpect(jsonPath("$.items[0].link").value("/profile.html"));

        lift(admin, restrictionId, "  ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").value("required"));
        lift(admin, restrictionId, "Проверили, жалобы не подтвердились")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LIFTED"))
                .andExpect(jsonPath("$.liftReason").value("Проверили, жалобы не подтвердились"));
        lift(admin, restrictionId, "Ещё раз").andExpect(status().isOk())
                .andExpect(jsonPath("$.liftReason").value("Проверили, жалобы не подтвердились"));
        assertEquals(2L, count("select count(*) from admin_actions where user_id = ?", driver.getId()));
        assertEquals(2L, count("select count(*) from notifications where recipient_id = ? and admin_action_id is not null",
                driver.getId()));

        searchCargo().andExpect(jsonPath("$.items[*].id", hasItem(driverOwn.getId().toString())));
        offer(driver, cargo(client)).andExpect(status().isCreated());
        mvc.perform(get("/api/account").with(as(driver))).andExpect(jsonPath("$.restriction").isEmpty());
        mvc.perform(get("/api/admin/users/{id}/restrictions", driver.getId()).with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").isEmpty())
                .andExpect(jsonPath("$.history[0].status").value("LIFTED"))
                .andExpect(jsonPath("$.history[0].liftedBy.id").value(admin.getId().toString()));
    }

    @Test
    void expiredRestrictionNoLongerApplies() throws Exception {
        User admin = admin();
        User client = account("Клиент", RoleName.CLIENT);
        User driver = driver("Водитель");
        CargoRequest own = cargo(driver);
        jdbc.update("""
                insert into user_restrictions (user_id, type, reason, ends_at, created_by_id, created_at)
                values (?, 'ACTIONS', 'Истёкшее', now() - interval '1 hour', ?, now() - interval '2 hours')
                """, driver.getId(), admin.getId());

        searchCargo().andExpect(jsonPath("$.items[*].id", hasItem(own.getId().toString())));
        offer(driver, cargo(client)).andExpect(status().isCreated());
        mvc.perform(get("/api/admin/users/{id}/restrictions", driver.getId()).with(as(admin)))
                .andExpect(jsonPath("$.active").isEmpty())
                .andExpect(jsonPath("$.history[0].status").value("EXPIRED"));
        String expiredId = jdbc.queryForObject("select id from user_restrictions where user_id = ?", String.class, driver.getId());
        lift(admin, expiredId, "Снять").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("restriction_not_active"));
        restrict(admin, driver, restriction("ACTIONS", "Новое", true, null)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.permanent").value(true))
                .andExpect(jsonPath("$.endsAt").isEmpty());
    }

    @Test
    void loginBlockEndsOpenSessionsAndRejectsLogin() throws Exception {
        User admin = admin();
        User client = account("Клиент", RoleName.CLIENT);
        MockHttpSession session = login(client).andExpect(status().isNoContent()).andReturn()
                .getRequest().getSession(false) instanceof MockHttpSession value ? value : null;
        mvc.perform(get("/api/account").session(session)).andExpect(status().isOk());

        restrict(admin, client, restriction("LOGIN", "Мошенничество", true, null)).andExpect(status().isCreated());

        mvc.perform(get("/api/account").session(session)).andExpect(status().isUnauthorized());
        login(client).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("account_blocked"))
                .andExpect(jsonPath("$.restriction.type").value("LOGIN"))
                .andExpect(jsonPath("$.restriction.reason").value("Мошенничество"))
                .andExpect(jsonPath("$.restriction.permanent").value(true));
        mvc.perform(post("/api/auth/login").with(csrf()).param("email", client.getEmail()).param("password", "wrong-pass"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("invalid_credentials"));

        String restrictionId = jdbc.queryForObject("select id from user_restrictions where user_id = ?", String.class,
                client.getId());
        lift(admin, restrictionId, "Разобрались").andExpect(status().isOk());
        login(client).andExpect(status().isNoContent());
    }

    @Test
    void removedListingIsHiddenAndNotRestoredWithRestrictionLift() throws Exception {
        User admin = admin();
        User client = account("Клиент", RoleName.CLIENT);
        User driver = driver("Водитель");
        CargoRequest removed = cargo(client);
        CargoRequest kept = cargo(client);
        String pendingOffer = id(offer(driver, removed).andExpect(status().isCreated()));

        remove(admin, "CARGO", removed.getId(), "").andExpect(status().isBadRequest());
        remove(admin, "ANIMALS", removed.getId(), "Не тот тип").andExpect(status().isNotFound());
        String removedAt = read(remove(admin, "CARGO", removed.getId(), "Запрещённый груз")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.removed").value(true))
                .andExpect(jsonPath("$.removalReason").value("Запрещённый груз"))
                .andExpect(jsonPath("$.visibleInSearch").value(false))
                .andExpect(jsonPath("$.author.id").value(client.getId().toString()))).get("removedAt").asText();
        remove(admin, "CARGO", removed.getId(), "Повтор").andExpect(status().isOk())
                .andExpect(jsonPath("$.removedAt").value(removedAt))
                .andExpect(jsonPath("$.removalReason").value("Запрещённый груз"));

        mvc.perform(get("/api/cargo-offers/{id}", pendingOffer).with(as(driver)))
                .andExpect(jsonPath("$.status").value("NOT_SELECTED"));
        mvc.perform(get("/api/cargo-requests/{id}", removed.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.acceptingOffers").value(false));
        offer(driver, removed).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("publication_closed"));
        assertEquals(1L, count("select count(*) from admin_actions where target_id = ?", removed.getId()));
        notifications(client).andExpect(jsonPath("$.items[0].type").value("LISTING_REMOVED"))
                .andExpect(jsonPath("$.items[0].reason").value("Запрещённый груз"))
                .andExpect(jsonPath("$.items[0].targetType").value("CARGO"))
                .andExpect(jsonPath("$.items[0].link").value("/details.html?type=cargo&id=" + removed.getId()));
        assertEquals(1L, count("select count(*) from notifications where recipient_id = ? and type = 'LISTING_REMOVED'",
                client.getId()));
        assertEquals(1L, count("""
                select count(*) from status_history h join cargo_offers o on o.id = h.entity_id
                where h.entity_type = 'CARGO_OFFER' and o.cargo_request_id = ? and h.status = 'NOT_SELECTED'
                  and h.admin_action_id is not null
                """, removed.getId()));

        String restrictionId = id(restrict(admin, client, restriction("ACTIONS", "Проверка", true, null))
                .andExpect(status().isCreated()));
        searchCargo().andExpect(jsonPath("$.items[*].id", not(hasItem(kept.getId().toString()))));
        lift(admin, restrictionId, "Готово").andExpect(status().isOk());
        searchCargo()
                .andExpect(jsonPath("$.items[*].id", hasItem(kept.getId().toString())))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(removed.getId().toString()))));

        mvc.perform(get("/api/admin/listings").with(as(admin))
                        .param("type", "CARGO").param("authorId", client.getId().toString()).param("removed", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(removed.getId().toString()))
                .andExpect(jsonPath("$.items[0].status").value("OPEN"));
        mvc.perform(get("/api/admin/listings").with(as(admin)).param("q", "Клиент-" + routeKey.substring(16, 24)))
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/admin/actions").with(as(admin))
                        .param("targetType", "LISTING").param("targetId", removed.getId().toString()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].action").value("LISTING_REMOVED"))
                .andExpect(jsonPath("$.items[0].admin.id").value(admin.getId().toString()))
                .andExpect(jsonPath("$.items[0].changes.removed.to").value(true))
                .andExpect(jsonPath("$.items[0].changes.closedPending").value(1));
    }

    @Test
    void adminCancelsAcceptedOrderOnlyForFullyBlockedParticipantOnce() throws Exception {
        User admin = admin();
        User client = account("Клиент", RoleName.CLIENT);
        User driver = driver("Водитель");
        User stranger = account("Посторонний", RoleName.CLIENT);
        CargoRequest cargo = cargo(client);
        String offerId = id(offer(driver, cargo).andExpect(status().isCreated()));
        CargoRequest notAccepted = cargo(client);
        offer(driver, notAccepted).andExpect(status().isCreated());

        cancel(admin, cargo.getId(), "Водитель пропал").andExpect(status().isNotFound());
        mvc.perform(post("/api/cargo-offers/{id}/accept", offerId).with(csrf()).with(as(client)))
                .andExpect(status().isOk());
        cancel(admin, cargo.getId(), "Водитель пропал").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("participant_not_blocked"));
        restrict(admin, driver, restriction("ACTIONS", "Только запрет", true, null)).andExpect(status().isCreated());
        cancel(admin, cargo.getId(), "Водитель пропал").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("participant_not_blocked"));
        restrict(admin, driver, restriction("LOGIN", "Водитель не выходит на связь", true, null))
                .andExpect(status().isCreated());
        assertEquals("DRIVER_SELECTED", cargoStatus(cargo));

        mvc.perform(get("/api/admin/orders/CARGO/{id}", cargo.getId()).with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancellable").value(true))
                .andExpect(jsonPath("$.participants[1].role").value("DRIVER"))
                .andExpect(jsonPath("$.participants[1].activeRestrictions.length()").value(2))
                .andExpect(jsonPath("$.conditions.price").value("2800.00"));
        cancel(admin, cargo.getId(), " ").andExpect(status().isBadRequest());
        cancel(admin, cargo.getId(), "Водитель пропал")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellable").value(false))
                .andExpect(jsonPath("$.adminActions[0].action").value("ORDER_CANCELLED"))
                .andExpect(jsonPath("$.adminActions[0].changes.status.from").value("DRIVER_SELECTED"));
        cancel(admin, cargo.getId(), "Повтор").andExpect(status().isOk())
                .andExpect(jsonPath("$.adminActions.length()").value(1));
        assertEquals("CANCELLED", cargoStatus(cargo));
        assertEquals(1L, count("select count(*) from admin_actions where action = 'ORDER_CANCELLED' and target_id = ?",
                cargo.getId()));
        assertEquals(1L, count("select count(*) from notifications where recipient_id = ? and type = 'ORDER_CANCELLED_BY_ADMIN'",
                client.getId()));
        assertEquals(1L, count("select count(*) from notifications where recipient_id = ? and type = 'ORDER_CANCELLED_BY_ADMIN'",
                driver.getId()));

        JsonNode history = read(mvc.perform(get("/api/orders/CARGO/{id}/history", cargo.getId()).with(as(client)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelledByAdmin").value(true))
                .andExpect(jsonPath("$.cancellationReason").value("Водитель пропал")));
        JsonNode last = history.get("history").get(history.get("history").size() - 1);
        assertEquals("CANCELLED", last.get("status").asText());
        assertEquals("CARGO_REQUEST", last.get("entity").asText());
        assertEquals(true, last.get("byAdmin").asBoolean());
        assertEquals("Водитель пропал", last.get("reason").asText());
        mvc.perform(get("/api/orders/CARGO/{id}/history", cargo.getId()).with(as(stranger)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/orders/CARGO/{id}/history", notAccepted.getId()).with(as(client)))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/admin/orders").with(as(admin))
                        .param("type", "CARGO").param("participantId", driver.getId().toString()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(cargo.getId().toString()))
                .andExpect(jsonPath("$.items[0].status").value("CANCELLED"))
                .andExpect(jsonPath("$.items[0].customer.id").value(client.getId().toString()))
                .andExpect(jsonPath("$.items[0].driver.id").value(driver.getId().toString()));
        mvc.perform(get("/api/admin/orders").with(as(admin))
                        .param("status", "DRIVER_SELECTED").param("participantId", driver.getId().toString()))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void administratorCannotActAsCustomerOrBeRestricted() throws Exception {
        User admin = admin();
        User other = admin();
        createCargo(admin).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("forbidden"));
        restrict(admin, other, restriction("ACTIONS", "Проверка", true, null))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("cannot_restrict_admin"));
        restrict(admin, account("Клиент", RoleName.CLIENT), restriction("ACTIONS", "Проверка", false, null))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.endsAt").value("required"));
        restrict(admin, account("Клиент", RoleName.CLIENT), restriction("ACTIONS", "Проверка", false,
                "\"" + OffsetDateTime.now(ZoneOffset.ofHours(6)).minusHours(1).withNano(0) + "\""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.endsAt").value("must_be_future"));
        restrict(admin, account("Клиент", RoleName.CLIENT), restriction("ACTIONS", "Проверка", true,
                "\"" + OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(1).withNano(0) + "\""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.endsAt").value("invalid"));
        restrict(admin, account("Клиент", RoleName.CLIENT), "{\"type\":\"BAN\",\"reason\":\"x\",\"permanent\":true}")
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/users/{id}/restrictions", UUID.randomUUID()).with(csrf()).with(as(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(restriction("ACTIONS", "Нет", true, null)))
                .andExpect(status().isNotFound());
    }

    private ResultActions restrict(User admin, User target, String body) throws Exception {
        return mvc.perform(post("/api/admin/users/{id}/restrictions", target.getId()).with(csrf()).with(as(admin))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions lift(User admin, String restrictionId, String text) throws Exception {
        return mvc.perform(post("/api/admin/restrictions/{id}/lift", restrictionId).with(csrf()).with(as(admin))
                .contentType(MediaType.APPLICATION_JSON).content(reason(text)));
    }

    private ResultActions remove(User admin, String type, UUID id, String text) throws Exception {
        return mvc.perform(post("/api/admin/listings/{type}/{id}/remove", type, id).with(csrf()).with(as(admin))
                .contentType(MediaType.APPLICATION_JSON).content(reason(text)));
    }

    private ResultActions cancel(User admin, UUID id, String text) throws Exception {
        return mvc.perform(post("/api/admin/orders/CARGO/{id}/cancel", id).with(csrf()).with(as(admin))
                .contentType(MediaType.APPLICATION_JSON).content(reason(text)));
    }

    private ResultActions offer(User driver, CargoRequest cargo) throws Exception {
        return mvc.perform(post("/api/cargo-requests/{id}/offers", cargo.getId()).with(csrf()).with(as(driver))
                .contentType(MediaType.APPLICATION_JSON).content("{\"price\":\"2800\",\"comment\":null}"));
    }

    private ResultActions createCargo(User author) throws Exception {
        String departure = OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(2).withNano(0).toString();
        return mvc.perform(post("/api/cargo-requests").with(csrf()).with(as(author))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"from":{"label":"Бишкек","latitude":42.87,"longitude":74.59,"localityKey":"%1$s:from","localityName":"Бишкек"},
                         "to":{"label":"Токмок","latitude":42.84,"longitude":75.29,"localityKey":"%1$s:to","localityName":"Токмок"},
                         "departureAt":"%2$s","vehicleType":"PORTER","cargoType":"Мебель","weightKg":"100",
                         "dimensions":"Диван","budget":"2500","comment":null}
                        """.formatted(routeKey, departure)));
    }

    private ResultActions searchCargo() throws Exception {
        return mvc.perform(get("/api/cargo-requests")
                .param("fromLocalityKey", routeKey + ":from").param("toLocalityKey", routeKey + ":to").param("size", "50"))
                .andExpect(status().isOk());
    }

    private ResultActions notifications(User user) throws Exception {
        return mvc.perform(get("/api/notifications").with(as(user))).andExpect(status().isOk());
    }

    private ResultActions login(User user) throws Exception {
        return mvc.perform(post("/api/auth/login").with(csrf())
                .param("email", user.getEmail()).param("password", PASSWORD));
    }

    private String cargoStatus(CargoRequest cargo) {
        return jdbc.queryForObject("select status from cargo_requests where id = ?", String.class, cargo.getId());
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private static String restriction(String type, String reason, boolean permanent, String endsAt) {
        return "{\"type\":\"" + type + "\",\"reason\":\"" + reason + "\",\"permanent\":" + permanent
                + ",\"endsAt\":" + endsAt + "}";
    }

    private static String reason(String text) {
        return "{\"reason\":\"" + text + "\"}";
    }

    private String id(ResultActions result) throws Exception {
        return read(result).get("id").asText();
    }

    private JsonNode read(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private static RequestPostProcessor as(User user) {
        boolean admin = user.getRoles().stream().anyMatch(role -> role.getRoleName() == RoleName.ADMIN);
        return admin ? user(user.getEmail()).roles("ADMIN") : user(user.getEmail());
    }

    private CargoRequest cargo(User client) {
        CargoRequest request = new CargoRequest();
        request.setClient(client);
        request.setFrom(location("from"));
        request.setTo(location("to"));
        request.setDepartureAt(OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(2));
        request.setCargoType("Мебель");
        request.setVehicleType(VehicleType.PORTER);
        request.setWeightKg(new BigDecimal("150.000"));
        request.setDimensions("Диван");
        request.setBudget(new BigDecimal("2500.00"));
        return cargoRequests.saveAndFlush(request);
    }

    private User admin() {
        return account("Админ", RoleName.ADMIN);
    }

    private User driver(String name) {
        User user = account(name, RoleName.DRIVER);
        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(user);
        vehicle.setType(VehicleType.PORTER);
        vehicle.setBrand("Hyundai");
        vehicle.setModel("Porter");
        vehicle.setColor("White");
        vehicle.setLicensePlate("M" + UUID.randomUUID().toString().substring(0, 8));
        vehicle.setPassengerCapacity(2);
        vehicle.setLoadCapacityKg(new BigDecimal("1000.000"));
        vehicles.saveAndFlush(vehicle);
        return user;
    }

    private User account(String name, RoleName extraRole) {
        User user = new User();
        user.setName(name + "-" + routeKey.substring(16, 24));
        user.setEmail("moderation-" + UUID.randomUUID() + "@example.com");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setPhone("+996700123456");
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        if (extraRole != RoleName.CLIENT) user.addRole(roles.findByRoleName(extraRole).orElseThrow());
        user = users.saveAndFlush(user);
        testUsers.add(user.getId());
        return user;
    }

    private Location location(String side) {
        Location location = new Location();
        location.setLabel(side.equals("from") ? "Бишкек" : "Токмок");
        location.setLatitude(new BigDecimal("42.8700000"));
        location.setLongitude(new BigDecimal("74.5900000"));
        location.setLocalityKey(routeKey + ":" + side);
        location.setLocalityName(location.getLabel());
        return location;
    }
}
