package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.service.DriverBalanceService;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DriverBalanceController.class)
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class DriverBalanceTopUpControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean DriverBalanceService balances;
    @MockitoBean UserService users;

    @Test
    void authenticationAndCsrfAreRequiredBeforeAnyCredit() throws Exception {
        String body = body("500");
        mvc.perform(post("/api/balance/top-ups").with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/balance/top-ups").with(user("driver"))
                .contentType("application/json").content(body)).andExpect(status().isForbidden());
        verifyNoInteractions(balances, users);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.001", "1000000000.01", "null"})
    void rejectsInvalidAmountsBeforeCallingTheService(String amount) throws Exception {
        mvc.perform(post("/api/balance/top-ups").with(user("driver")).with(csrf())
                .contentType("application/json").content(body(amount)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("validation_failed"));
        verifyNoInteractions(balances, users);
    }

    @Test
    void requiresARetryKey() throws Exception {
        mvc.perform(post("/api/balance/top-ups").with(user("driver")).with(csrf())
                .contentType("application/json").content("{\"amount\":500}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(balances, users);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.01", "500.25", "1000000000.00"})
    void acceptsValidAmountsAndResolvesTheOwnerFromTheSession(String amount) throws Exception {
        User driver = new User(); driver.setId(UUID.randomUUID());
        when(users.getCurrentUser()).thenReturn(driver);
        String content = body(amount);
        mvc.perform(post("/api/balance/top-ups").with(user("driver")).with(csrf())
                .contentType("application/json").content(content)).andExpect(status().isOk());
        verify(balances).topUp(eq(driver), argThat(value -> value.amount().compareTo(new BigDecimal(amount)) == 0
                && value.requestId() != null));
    }

    private static String body(String amount) {
        return "{\"amount\":" + amount + ",\"requestId\":\"" + UUID.randomUUID() + "\"}";
    }
}
