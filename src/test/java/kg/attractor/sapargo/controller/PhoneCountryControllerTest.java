package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.PhoneCountry;
import kg.attractor.sapargo.service.*;
import kg.attractor.sapargo.service.impl.AccountServiceImpl;
import kg.attractor.sapargo.service.impl.AuthServiceImpl;
import kg.attractor.sapargo.repository.PasswordResetTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({PhoneCountryController.class, AccountController.class, AuthController.class})
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class,
        AccountServiceImpl.class, AuthServiceImpl.class})
class PhoneCountryControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean UserService users;
    @MockitoBean VehicleService vehicles;
    @MockitoBean RestrictionService restrictions;
    @MockitoBean TransactionTemplate transactions;
    @MockitoBean PasswordResetService passwordResetService;
    @MockitoBean PasswordResetTokenRepository passwordResetTokens;
    private User account;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void prepare() {
        account = new User();
        account.setId(UUID.randomUUID());
        account.setName("Phone test");
        account.setEmail("phone@example.com");
        account.setPhone("legacy value");
        when(users.getCurrentUser()).thenReturn(account);
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));
        when(transactions.execute(any())).thenAnswer(call ->
                ((TransactionCallback<Object>) call.getArgument(0)).doInTransaction(mock(TransactionStatus.class)));
        when(users.create(anyString(), anyString(), anyString(), nullable(String.class), any(), any()))
                .thenAnswer(call -> {
                    account.setPhone(call.getArgument(3));
                    account.setLanguage(Language.RU);
                    return account;
                });
    }

    @Test
    void exposesExactlyTenCountriesWithoutAuthentication() throws Exception {
        mvc.perform(get("/api/phone-countries")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10))
                .andExpect(jsonPath("$[4].id").value("KG"))
                .andExpect(jsonPath("$[4].nameRu").value("Кыргызстан"))
                .andExpect(jsonPath("$[4].nameKy").value("Кыргызстан"))
                .andExpect(jsonPath("$[4].callingCode").value("+996"))
                .andExpect(jsonPath("$[4].nationalLengths[0]").value(9));
    }

    @ParameterizedTest
    @EnumSource(PhoneCountry.class)
    void bothWriteEndpointsEnforceEveryCountry(PhoneCountry country) throws Exception {
        String full = country.callingCode() + country.example();
        mvc.perform(patch("/api/account/phone").with(user("phone@example.com")).with(csrf())
                        .contentType("application/json").content("{\"phoneCountry\":\"" + country + "\",\"phone\":\"" + country.example() + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value(full));
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json")
                        .content(registration(country.name(), country.example())))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.phone").value(full));
        clearInvocations(users);
        mvc.perform(patch("/api/account/phone").with(user("phone@example.com")).with(csrf())
                        .contentType("application/json").content("{\"phoneCountry\":\"" + country + "\",\"phone\":\"00000000\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.phone").value("invalid_phone"));
        mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json")
                        .content(registration(country.name(), "00000000")))
                .andExpect(status().isBadRequest());
        verify(users, never()).save(any());
        verify(users, never()).create(any(), any(), any(), any(), any(), any());
        assertEquals(full, account.getPhone());
    }

    @Test
    void rejectsApiBypassesAndPreservesOldValuesUntilExplicitReplacement() throws Exception {
        mvc.perform(get("/api/account").with(user("phone@example.com")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value("legacy value"));
        for (String payload : new String[]{
                "{\"phoneCountry\":\"US\",\"phone\":\"700123456\"}",
                "{\"phoneCountry\":\"KG\",\"phone\":\"+998912345678\"}",
                "{\"phoneCountry\":\"RU\",\"phone\":\"+77710009998\"}",
                "{\"phoneCountry\":\"KZ\",\"phone\":\"+79123456789\"}",
                "{\"phone\":\"700123456\"}",
                "{\"phoneCountry\":\"KG\",\"phone\":null}"}) {
            mvc.perform(patch("/api/account/phone").with(user("phone@example.com")).with(csrf())
                            .contentType("application/json").content(payload))
                    .andExpect(status().isBadRequest());
            assertEquals("legacy value", account.getPhone());
        }
        verify(users, never()).save(any());
        mvc.perform(patch("/api/account/phone").with(user("phone@example.com")).with(csrf())
                        .contentType("application/json").content("{\"phone\":\"+996 (700) 123-456\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value("+996700123456"));
        mvc.perform(patch("/api/account/phone").with(csrf()).contentType("application/json")
                        .content("{\"phoneCountry\":\"KG\",\"phone\":\"700123456\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/account/phone").with(user("phone@example.com")).contentType("application/json")
                        .content("{\"phoneCountry\":\"KG\",\"phone\":\"700123456\"}"))
                .andExpect(status().isForbidden());
    }

    private String registration(String country, String phone) {
        return "{\"name\":\"Phone test\",\"email\":\"phone@example.com\",\"password\":\"password123\","
                + "\"passwordConfirmation\":\"password123\",\"language\":\"ru\",\"phoneCountry\":\""
                + country + "\",\"phone\":\"" + phone + "\"}";
    }
}
