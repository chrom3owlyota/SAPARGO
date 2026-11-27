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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminDriverBalanceIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired VehicleRepository vehicles;
    @Autowired CargoRequestRepository cargoRequests;

    private final String suffix = UUID.randomUUID().toString().substring(0, 8);
    private String driverEmail;
    private UUID driverId;
    private String otherEmail;
    private String clientEmail;
    private String adminEmail;
    private User client;

    @BeforeEach
    void initialize() {
        User driver = account("Водитель баланс " + suffix, RoleName.DRIVER);
        vehicle(driver);
        driverEmail = driver.getEmail();
        driverId = driver.getId();
        otherEmail = account("Другой водитель " + suffix, RoleName.DRIVER).getEmail();
        client = account("Клиент " + suffix, RoleName.CLIENT);
        clientEmail = client.getEmail();
        adminEmail = account("Админ " + suffix, RoleName.ADMIN).getEmail();
        for (String email : List.of(driverEmail, otherEmail)) {
            jdbc.update("insert into driver_balances(driver_id, amount) values (?, 0) on conflict do nothing", id(email));
        }
    }

    @Test
    void onlyAdministratorReachesBalanceAdministration() throws Exception {
        String base = "/api/admin/balances/" + driverId;
        List<MockHttpServletRequestBuilder> requests = List.of(
                get("/api/admin/balances"),
                get(base),
                get(base + "/operations"),
                get(base + "/operations/" + UUID.randomUUID()),
                post(base + "/top-ups").with(csrf()).contentType("application/json").content(topUp("100", "Наличные")),
                post(base + "/adjustments").with(csrf()).contentType("application/json").content(adjustment("10", "Ошибка", null)));
        for (MockHttpServletRequestBuilder request : requests) {
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.with(user(clientEmail))).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("forbidden"));
            mvc.perform(request.with(user(driverEmail))).andExpect(status().isForbidden());
        }
        assertEquals(0, operations());
    }

    @Test
    void listsSearchesFiltersAndSortsDriverBalances() throws Exception {
        UUID other = id(otherEmail);
        jdbc.update("insert into driver_balances(driver_id, amount) values (?, 0) on conflict do nothing", other);
        jdbc.update("update driver_balances set amount = -150 where driver_id = ?", driverId);
        jdbc.update("update driver_balances set amount = 300 where driver_id = ?", other);

        admin(get("/api/admin/balances").param("q", driverEmail))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].driver.id").value(driverId.toString()))
                .andExpect(jsonPath("$.items[0].amount").value("-150.00"))
                .andExpect(jsonPath("$.items[0].negative").value(true))
                .andExpect(jsonPath("$.negativeCount").value(greaterThanOrEqualTo(1)));
        admin(get("/api/admin/balances").param("q", driverId.toString()))
                .andExpect(jsonPath("$.totalElements").value(1));
        admin(get("/api/admin/balances").param("sign", "NEGATIVE").param("size", "50"))
                .andExpect(jsonPath("$.items[*].driver.id", hasItem(driverId.toString())))
                .andExpect(jsonPath("$.items[*].driver.id", not(hasItem(other.toString()))));
        admin(get("/api/admin/balances").param("sign", "POSITIVE").param("size", "50"))
                .andExpect(jsonPath("$.items[*].driver.id", hasItem(other.toString())))
                .andExpect(jsonPath("$.items[*].driver.id", not(hasItem(driverId.toString()))));
        admin(get("/api/admin/balances").param("sort", "amount,asc").param("size", "1"))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.size").value(1));
        String lowest = json.readTree(admin(get("/api/admin/balances").param("sort", "amount,asc").param("size", "1"))
                .andReturn().getResponse().getContentAsString()).get("items").get(0).get("amount").asText();
        String highest = json.readTree(admin(get("/api/admin/balances").param("sort", "amount,desc").param("size", "1"))
                .andReturn().getResponse().getContentAsString()).get("items").get(0).get("amount").asText();
        assertEquals(true, new BigDecimal(lowest).compareTo(new BigDecimal(highest)) <= 0);
        admin(get("/api/admin/balances").param("sign", "DEBT")).andExpect(status().isBadRequest());
        admin(get("/api/admin/balances").param("sort", "name")).andExpect(status().isBadRequest());
        admin(get("/api/admin/balances").param("size", "51")).andExpect(status().isBadRequest());
        admin(get("/api/admin/balances/" + id(clientEmail))).andExpect(status().isNotFound());
    }

    @Test
    void textSearchDoesNotMatchDigitsInUnrelatedPhoneNumbers() throws Exception {
        String phone;
        do {
            phone = "+996700" + String.format("%06d", Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 1_000_000));
        } while (jdbc.queryForObject("select count(*) from users where phone = ?", Integer.class, phone) != 0);
        jdbc.update("update users set name = ?, email = ?, phone = ? where id = ?",
                "Искомый водитель 9", "driver9@demo.test", phone, driverId);
        jdbc.update("update users set phone = ? where id = ?", "+996700000002", id(otherEmail));

        String formattedPhone = "+996 (700) " + phone.substring(7, 10) + "-" + phone.substring(10);
        for (String query : List.of("driver9@demo.test", "Искомый водитель 9", formattedPhone)) {
            admin(get("/api/admin/balances").param("q", query))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.items[0].driver.id").value(driverId.toString()));
        }
        admin(get("/api/admin/balances").param("q", "missing9@demo.test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void topUpRestoresDriverActionsOnceAndKeepsAuthor() throws Exception {
        jdbc.update("update driver_balances set amount = -150 where driver_id = ?", driverId);
        quote().andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("driver_balance_negative"));
        admin(get("/api/admin/balances/" + driverId))
                .andExpect(jsonPath("$.negative").value(true))
                .andExpect(jsonPath("$.canTakeNewOrders").value(false));

        UUID request = UUID.randomUUID();
        String operation = json.readTree(topUp(request, "200", " Наличные в офисе ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.repeated").value(false))
                .andExpect(jsonPath("$.operation.type").value("TOP_UP"))
                .andExpect(jsonPath("$.operation.amount").value("200.00"))
                .andExpect(jsonPath("$.operation.balanceBefore").value("-150.00"))
                .andExpect(jsonPath("$.operation.balanceAfter").value("50.00"))
                .andExpect(jsonPath("$.operation.reason").value("Наличные в офисе"))
                .andExpect(jsonPath("$.operation.createdBy.id").value(id(adminEmail).toString()))
                .andExpect(jsonPath("$.balance.amount").value("50.00"))
                .andExpect(jsonPath("$.balance.negative").value(false))
                .andExpect(jsonPath("$.balance.canTakeNewOrders").value(true))
                .andReturn().getResponse().getContentAsString()).get("operation").get("id").asText();
        topUp(request, "200.00", "Наличные в офисе  ").andExpect(status().isOk())
                .andExpect(jsonPath("$.repeated").value(true))
                .andExpect(jsonPath("$.operation.id").value(operation))
                .andExpect(jsonPath("$.operation.reason").value("Наличные в офисе"))
                .andExpect(jsonPath("$.balance.amount").value("50.00"));
        for (String[] changed : List.of(new String[]{"300", "Наличные в офисе"},
                new String[]{"200", "Наличные в офисе, квитанция 13"})) {
            topUp(request, changed[0], changed[1]).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("request_id_reused"));
        }
        admin(get("/api/admin/balances/" + driverId + "/operations/" + operation))
                .andExpect(jsonPath("$.operation.reason").value("Наличные в офисе"))
                .andExpect(jsonPath("$.operation.amount").value("200.00"));
        assertEquals(1, operations());
        assertEquals(1, jdbc.queryForObject("select count(*) from admin_actions where action = 'BALANCE_TOPPED_UP' and target_id = ?",
                Integer.class, UUID.fromString(operation)));

        quote().andExpect(status().isCreated());
        mvc.perform(get("/api/balance").with(user(driverEmail)))
                .andExpect(jsonPath("$.amount").value(50.0))
                .andExpect(jsonPath("$.restricted").value(false));
        mvc.perform(get("/api/balance/operations").with(user(driverEmail)))
                .andExpect(jsonPath("$.items[0].type").value("TOP_UP"))
                .andExpect(jsonPath("$.items[0].reason").value("Наличные в офисе"));
    }

    @Test
    void actionLogShowsWhoseBalanceChanged() throws Exception {
        UUID other = id(otherEmail);
        String first = json.readTree(admin(post("/api/admin/balances/" + driverId + "/top-ups").with(csrf())
                        .contentType("application/json").content(topUp("100", "Наличные")))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("operation").get("id").asText();
        String second = json.readTree(admin(post("/api/admin/balances/" + other + "/top-ups").with(csrf())
                        .contentType("application/json").content(topUp("100", "Наличные")))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("operation").get("id").asText();
        String adminId = id(adminEmail).toString();

        admin(get("/api/admin/actions").param("targetId", first))
                .andExpect(jsonPath("$.items[0].admin.id").value(adminId))
                .andExpect(jsonPath("$.items[0].userId").value(driverId.toString()))
                .andExpect(jsonPath("$.items[0].user.id").value(driverId.toString()))
                .andExpect(jsonPath("$.items[0].user.name").value("Водитель баланс " + suffix));
        admin(get("/api/admin/actions").param("targetId", second))
                .andExpect(jsonPath("$.items[0].admin.id").value(adminId))
                .andExpect(jsonPath("$.items[0].user.id").value(other.toString()))
                .andExpect(jsonPath("$.items[0].user.name").value("Другой водитель " + suffix));
        admin(get("/api/admin/balances/" + other + "/operations/" + second))
                .andExpect(jsonPath("$.adminActions[0].user.name").value("Другой водитель " + suffix));
    }

    @Test
    void reusingAPaymentIdForAnotherDriverOrOperationCannotMoveMoney() throws Exception {
        UUID requestId = UUID.randomUUID();
        String body = """
                {"amount":"100.00","reason":"Пополнение","requestId":"%s"}
                """.formatted(requestId);
        String operationId = json.readTree(topUp(requestId, "100.00", "Пополнение")
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray())
                .get("operation").get("id").asText();
        UUID otherDriver = id(otherEmail);
        for (String path : List.of("/api/admin/balances/" + otherDriver + "/top-ups",
                "/api/admin/balances/" + driverId + "/adjustments")) {
            admin(post(path).with(csrf()).contentType("application/json").content(body))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("request_id_reused"));
        }
        admin(get("/api/admin/balances/" + otherDriver))
                .andExpect(jsonPath("$.amount").value("0.00"))
                .andExpect(jsonPath("$.operationsCount").value(0));
        admin(get("/api/admin/balances/" + driverId))
                .andExpect(jsonPath("$.amount").value("100.00"))
                .andExpect(jsonPath("$.operationsCount").value(1));
        admin(get("/api/admin/balances/" + driverId + "/operations/" + operationId))
                .andExpect(jsonPath("$.adminActions.length()").value(1));
    }

    @Test
    void repeatedAdjustmentMustMatchEveryCheckedField() throws Exception {
        String first = json.readTree(topUp(UUID.randomUUID(), "100", "Первое пополнение")
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("operation").get("id").asText();
        String second = json.readTree(topUp(UUID.randomUUID(), "40", "Второе пополнение")
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("operation").get("id").asText();
        UUID request = UUID.randomUUID();
        String adjustment = json.readTree(adjust(adjustment(request, "-100", "Ошибочное пополнение", first))
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("operation").get("id").asText();
        adjust(adjustment(request, "-100.00", " Ошибочное пополнение ", first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repeated").value(true))
                .andExpect(jsonPath("$.operation.id").value(adjustment))
                .andExpect(jsonPath("$.balance.amount").value("40.00"));
        for (String body : List.of(
                adjustment(request, "-90", "Ошибочное пополнение", first),
                adjustment(request, "-100", "Другая причина", first),
                adjustment(request, "-100", "Ошибочное пополнение", second),
                adjustment(request, "-100", "Ошибочное пополнение", null))) {
            adjust(body).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("request_id_reused"));
        }
        topUp(request, "100", "Ошибочное пополнение").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("request_id_reused"));
        assertEquals(3, operations());
        admin(get("/api/admin/balances/" + driverId))
                .andExpect(jsonPath("$.amount").value("40.00"));
        admin(get("/api/admin/balances/" + driverId + "/operations/" + adjustment))
                .andExpect(jsonPath("$.operation.reason").value("Ошибочное пополнение"))
                .andExpect(jsonPath("$.operation.correctsOperationId").value(first))
                .andExpect(jsonPath("$.adminActions.length()").value(1));
    }

    @Test
    void earlierStoredOperationIsComparedOnRepeat() throws Exception {
        UUID request = UUID.randomUUID();
        jdbc.update("insert into driver_balances(driver_id, amount) values (?, 500) on conflict (driver_id) do update set amount = 500",
                driverId);
        UUID operation = jdbc.queryForObject("""
                insert into balance_operations(driver_id, type, amount, balance_after, reason, created_by_id, request_id)
                values (?, 'TOP_UP', 500, 500, 'Квитанция №12', ?, ?) returning id
                """, UUID.class, driverId, id(adminEmail), request);
        topUp(request, "500", " Квитанция №12 ").andExpect(status().isOk())
                .andExpect(jsonPath("$.repeated").value(true))
                .andExpect(jsonPath("$.operation.id").value(operation.toString()));
        topUp(request, "500", "Квитанция №13").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("request_id_reused"));
        assertEquals(1, operations());
        admin(get("/api/admin/balances/" + driverId)).andExpect(jsonPath("$.amount").value("500.00"));
        assertEquals("Квитанция №12", jdbc.queryForObject("select reason from balance_operations where id = ?",
                String.class, operation));
    }

    @Test
    void rejectsInvalidTopUpsWithoutCreatingOperations() throws Exception {
        for (String amount : List.of("0", "-5", "1.001", "1000000000.01")) {
            topUp(UUID.randomUUID(), amount, "Наличные").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.amount").exists());
        }
        topUp(UUID.randomUUID(), "100", " ").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").value("required"));
        admin(post("/api/admin/balances/" + driverId + "/top-ups").with(csrf()).contentType("application/json")
                .content("{\"amount\":\"100\",\"reason\":\"Наличные\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.requestId").value("required"));
        admin(post("/api/admin/balances/" + driverId + "/top-ups").with(csrf()).contentType("application/json")
                .content("{\"amount\":\"abc\",\"reason\":\"Наличные\",\"requestId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest());
        admin(post("/api/admin/balances/" + id(clientEmail) + "/top-ups").with(csrf()).contentType("application/json")
                .content(topUp("100", "Наличные"))).andExpect(status().isNotFound());
        assertEquals(0, operations());
    }

    @Test
    void adjustmentsMoveBothWaysAndKeepHistoryImmutable() throws Exception {
        String topUpId = json.readTree(topUp(UUID.randomUUID(), "100", "Ошибочное пополнение")
                        .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("operation").get("id").asText();
        adjust(adjustment("-150", "Компенсация ошибочного пополнения", topUpId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.operation.type").value("ADJUSTMENT"))
                .andExpect(jsonPath("$.operation.amount").value("-150.00"))
                .andExpect(jsonPath("$.operation.balanceAfter").value("-50.00"))
                .andExpect(jsonPath("$.operation.correctsOperationId").value(topUpId))
                .andExpect(jsonPath("$.balance.negative").value(true));
        adjust(adjustment("50.00", "Возврат по жалобе", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.operation.balanceBefore").value("-50.00"))
                .andExpect(jsonPath("$.balance.amount").value("0.00"))
                .andExpect(jsonPath("$.balance.negative").value(false));
        adjust(adjustment("0", "Ноль", null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").value("invalid"));
        adjust(adjustment("10", "", null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").value("required"));
        adjust(adjustment("10", "Чужая операция", UUID.randomUUID().toString())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.correctsOperationId").value("invalid"));
        assertEquals(3, operations());

        String today = LocalDate.now(ZoneId.of("Asia/Bishkek")).toString();
        admin(get("/api/admin/balances/" + driverId + "/operations"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items[0].reason").value("Возврат по жалобе"))
                .andExpect(jsonPath("$.items[2].type").value("TOP_UP"));
        admin(get("/api/admin/balances/" + driverId + "/operations").param("type", "ADJUSTMENT")
                .param("from", today).param("to", today))
                .andExpect(jsonPath("$.totalElements").value(2));
        admin(get("/api/admin/balances/" + driverId + "/operations")
                .param("from", LocalDate.parse(today).plusDays(1).toString()))
                .andExpect(jsonPath("$.totalElements").value(0));
        admin(get("/api/admin/balances/" + driverId + "/operations").param("from", today)
                .param("to", LocalDate.parse(today).minusDays(1).toString()))
                .andExpect(status().isBadRequest());
        admin(get("/api/admin/balances/" + driverId + "/operations/" + topUpId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operation.createdBy.id").value(id(adminEmail).toString()))
                .andExpect(jsonPath("$.adminActions.length()").value(1))
                .andExpect(jsonPath("$.adminActions[0].action").value("BALANCE_TOPPED_UP"))
                .andExpect(jsonPath("$.adminActions[0].changes.balance.to").value(100.0));
        admin(get("/api/admin/balances/" + id(otherEmail) + "/operations/" + topUpId)).andExpect(status().isNotFound());
        admin(get("/api/admin/balances/" + driverId))
                .andExpect(jsonPath("$.amount").value("0.00"))
                .andExpect(jsonPath("$.operationsCount").value(3))
                .andExpect(jsonPath("$.lastChangedAt").exists());

        assertThrows(Exception.class, () -> jdbc.update(
                "update balance_operations set amount = 1 where id = ?", UUID.fromString(topUpId)));
    }

    private ResultActions quote() throws Exception {
        return mvc.perform(post("/api/cargo-requests/" + cargo().getId() + "/offers").with(user(driverEmail)).with(csrf())
                .contentType("application/json").content("{\"price\":\"2800\",\"comment\":null}"));
    }

    private CargoRequest cargo() {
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

    private Location location(String side) {
        Location location = new Location();
        location.setLabel(side);
        location.setLatitude(new BigDecimal("42.8700000"));
        location.setLongitude(new BigDecimal("74.5900000"));
        location.setLocalityKey("balance-test:" + suffix + ":" + side);
        location.setLocalityName(side);
        return location;
    }

    private void vehicle(User owner) {
        Vehicle vehicle = new Vehicle();
        vehicle.setOwner(owner);
        vehicle.setType(VehicleType.PORTER);
        vehicle.setBrand("Hyundai");
        vehicle.setModel("Porter");
        vehicle.setColor("White");
        vehicle.setLicensePlate("B" + suffix);
        vehicle.setPassengerCapacity(2);
        vehicle.setLoadCapacityKg(new BigDecimal("1000.000"));
        vehicles.saveAndFlush(vehicle);
    }

    private User account(String name, RoleName extraRole) {
        User user = new User();
        user.setName(name);
        user.setEmail("balance-admin-" + UUID.randomUUID() + "@example.com");
        user.setPassword("unused-test-hash");
        user.setPhone("+996700123456");
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        if (extraRole != RoleName.CLIENT) user.addRole(roles.findByRoleName(extraRole).orElseThrow());
        return users.saveAndFlush(user);
    }

    private ResultActions topUp(UUID request, String amount, String reason) throws Exception {
        return admin(post("/api/admin/balances/" + driverId + "/top-ups").with(csrf()).contentType("application/json")
                .content("{\"amount\":\"" + amount + "\",\"reason\":\"" + reason + "\",\"requestId\":\"" + request + "\"}"));
    }

    private ResultActions adjust(String body) throws Exception {
        return admin(post("/api/admin/balances/" + driverId + "/adjustments").with(csrf())
                .contentType("application/json").content(body));
    }

    private ResultActions admin(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(user(adminEmail).roles("ADMIN")));
    }

    private static String topUp(String amount, String reason) {
        return "{\"amount\":\"" + amount + "\",\"reason\":\"" + reason + "\",\"requestId\":\"" + UUID.randomUUID() + "\"}";
    }

    private static String adjustment(String amount, String reason, String corrects) {
        return adjustment(UUID.randomUUID(), amount, reason, corrects);
    }

    private static String adjustment(UUID request, String amount, String reason, String corrects) {
        return "{\"amount\":\"" + amount + "\",\"reason\":\"" + reason + "\",\"requestId\":\"" + request
                + "\",\"correctsOperationId\":" + (corrects == null ? "null" : "\"" + corrects + "\"") + "}";
    }

    private UUID id(String email) {
        return jdbc.queryForObject("select id from users where email = ?", UUID.class, email);
    }

    private int operations() {
        return jdbc.queryForObject("select count(*) from balance_operations where driver_id = ?", Integer.class, driverId);
    }
}
