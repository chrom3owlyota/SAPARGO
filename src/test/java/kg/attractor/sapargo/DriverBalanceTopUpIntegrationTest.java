package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.BalanceOperationType;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.service.DriverBalanceService;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DriverBalanceTopUpIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserService users;
    @Autowired DriverBalanceService balances;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    private User driver;
    private User other;
    private User client;

    @BeforeEach
    void setup() {
        driver = account(RoleName.DRIVER);
        other = account(RoleName.DRIVER);
        client = account(RoleName.CLIENT);
    }

    @Test
    void creditsOwnBalanceAndExposesPrivateHistoryWithoutCreatingAnAdminAction() throws Exception {
        int actionsBefore = jdbc.queryForObject("select count(*) from admin_actions", Integer.class);
        UUID request = UUID.randomUUID();
        var response = topUp(driver, "500.25", request).andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("TOP_UP"))
                .andExpect(jsonPath("$.balanceAfter").value(500.25))
                .andExpect(jsonPath("$.reason").value("DEMO_CARD_TOP_UP"))
                .andExpect(jsonPath("$.requestId").value(request.toString()))
                .andReturn().getResponse();
        String id = json.readTree(response.getContentAsByteArray()).get("id").asText();
        mvc.perform(get("/api/balance/operations").with(user(driver.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(id));
        mvc.perform(get("/api/balance/operations/" + id).with(user(other.getEmail())))
                .andExpect(status().isNotFound());
        assertEquals(new BigDecimal("500.25"), balances.current(driver).amount());
        assertEquals(new BigDecimal("0.00"), balances.current(other).amount());
        assertEquals(driver.getId(), jdbc.queryForObject("select created_by_id from balance_operations where id = ?",
                UUID.class, UUID.fromString(id)));
        assertEquals(actionsBefore, jdbc.queryForObject("select count(*) from admin_actions", Integer.class));
    }

    @Test
    void replayReturnsOriginalOperationEvenAfterAnotherTopUp() throws Exception {
        UUID request = UUID.randomUUID();
        var first = topUp(driver, "500", request).andExpect(status().isOk()).andReturn().getResponse();
        String id = json.readTree(first.getContentAsByteArray()).get("id").asText();
        topUp(driver, "25", UUID.randomUUID()).andExpect(status().isOk());
        topUp(driver, "500.00", request).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.balanceAfter").value(500));
        assertEquals(new BigDecimal("525.00"), balances.current(driver).amount());
        assertEquals(2, balances.history(driver, 0, 10).totalElements());
    }

    @Test
    void rejectsChangedAmountAndAKeyUsedByAnotherDriver() throws Exception {
        UUID request = UUID.randomUUID();
        topUp(driver, "500", request).andExpect(status().isOk());
        topUp(driver, "501", request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("request_id_reused"));
        topUp(other, "500", request).andExpect(status().isConflict());
        assertEquals(new BigDecimal("500.00"), balances.current(driver).amount());
        assertEquals(new BigDecimal("0.00"), balances.current(other).amount());
        assertEquals(1, balances.history(driver, 0, 10).totalElements());
    }

    @Test
    void doesNotReplayAnAdministrativeTopUpAsASelfServicePayment() throws Exception {
        UUID request = UUID.randomUUID();
        balances.adminOperation(driver, other, BalanceOperationType.TOP_UP, new BigDecimal("500"),
                "DEMO_CARD_TOP_UP", request, null);
        topUp(driver, "500", request).andExpect(status().isConflict());
        assertEquals(new BigDecimal("500.00"), balances.current(driver).amount());
        assertEquals(1, balances.history(driver, 0, 10).totalElements());
    }

    @Test
    void paysOffDebtAndLiftsTheBalanceRestriction() throws Exception {
        jdbc.update("update driver_balances set amount = -100 where driver_id = ?", driver.getId());
        topUp(driver, "40", UUID.randomUUID()).andExpect(status().isOk());
        assertTrue(balances.current(driver).restricted());
        topUp(driver, "60", UUID.randomUUID()).andExpect(status().isOk());
        assertFalse(balances.current(driver).restricted());
        balances.requireAvailable(driver);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.001", "1000000000.01", "null"})
    void rejectsInvalidAmountsWithoutWritingAnOperation(String amount) throws Exception {
        topUp(driver, amount, UUID.randomUUID()).andExpect(status().isBadRequest());
        assertEquals(new BigDecimal("0.00"), balances.current(driver).amount());
        assertEquals(0, balances.history(driver, 0, 10).totalElements());
    }

    @Test
    void requiresDriverAuthenticationCsrfAndRequestId() throws Exception {
        String body = "{\"amount\":500,\"requestId\":\"" + UUID.randomUUID() + "\"}";
        mvc.perform(post("/api/balance/top-ups").with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isUnauthorized());
        topUp(client, "500", UUID.randomUUID()).andExpect(status().isForbidden());
        mvc.perform(post("/api/balance/top-ups").with(user(driver.getEmail()))
                .contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(post("/api/balance/top-ups").with(user(driver.getEmail())).with(csrf())
                        .contentType("application/json").content("{\"amount\":500}"))
                .andExpect(status().isBadRequest());
        assertEquals(0, balances.history(driver, 0, 10).totalElements());
    }

    @Test
    void filtersHistoryByDirection() throws Exception {
        topUp(driver, "500", UUID.randomUUID()).andExpect(status().isOk());
        balances.adminOperation(driver, other, BalanceOperationType.ADJUSTMENT, new BigDecimal("-120"),
                "Исправление ошибки", UUID.randomUUID(), null);
        mvc.perform(get("/api/balance/operations").with(user(driver.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/balance/operations?direction=IN").with(user(driver.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].type").value("TOP_UP"));
        mvc.perform(get("/api/balance/operations?direction=OUT").with(user(driver.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].type").value("ADJUSTMENT"))
                .andExpect(jsonPath("$.items[0].reason").value("Исправление ошибки"));
        mvc.perform(get("/api/balance/operations?direction=OUT").with(user(other.getEmail())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/balance/operations?direction=SIDEWAYS").with(user(driver.getEmail())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.direction").value("invalid"));
    }

    private User account(RoleName role) {
        return users.create("Balance top-up", "balance-top-up-" + UUID.randomUUID() + "@test.local",
                "unused", "+996700000004", Language.RU, role);
    }

    private ResultActions topUp(User account, String amount, UUID requestId) throws Exception {
        return mvc.perform(post("/api/balance/top-ups").with(user(account.getEmail())).with(csrf())
                .contentType("application/json")
                .content("{\"amount\":" + amount + ",\"requestId\":\"" + requestId + "\"}"));
    }
}
