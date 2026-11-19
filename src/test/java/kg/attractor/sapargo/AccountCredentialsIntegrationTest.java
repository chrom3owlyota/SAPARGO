package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.service.impl.PasswordResetMailer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AccountCredentialsIntegrationTest {
    private static final String OLD_PASSWORD = "Account-old-12345";
    private static final String NEW_PASSWORD = "Account-new-67890";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @MockitoBean PasswordResetMailer mailer;
    private final List<String> emails = new ArrayList<>();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (String email : emails) users.findByEmailIgnoreCase(email).ifPresent(user -> {
            jdbc.update("delete from password_reset_tokens where user_id = ?", user.getId());
            jdbc.update("delete from user_roles where user_id = ?", user.getId());
            jdbc.update("delete from balance_operations where driver_id = ?", user.getId());
            jdbc.update("delete from driver_balances where driver_id = ?", user.getId());
            jdbc.update("delete from users where id = ?", user.getId());
        });
    }

    @Test
    void publishesActualAccountPolicyWithoutAuthentication() throws Exception {
        mvc.perform(get("/api/auth/rules")).andExpect(status().isOk())
                .andExpect(jsonPath("$.nameMinLength").value(1))
                .andExpect(jsonPath("$.nameMaxLength").value(100))
                .andExpect(jsonPath("$.passwordMinLength").value(8))
                .andExpect(jsonPath("$.passwordMaxLength").value(64))
                .andExpect(jsonPath("$.passwordMaxUtf8Bytes").value(72));
    }

    @Test
    void changesPasswordKeepsCurrentSessionAndInvalidatesOtherSessionsAndRecoveryLinks() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String email = register(session);
        MockHttpSession other = new MockHttpSession();
        login(other, email, OLD_PASSWORD).andExpect(status().isNoContent());
        String token = tokenFor(email);
        String previousSessionId = session.getId();

        change(session, OLD_PASSWORD, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        assertFalse(session.isInvalid());
        assertNotEquals(previousSessionId, session.getId());
        mvc.perform(get("/api/account").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
        json(patch("/api/account/name"), session, Map.of("name", "Still signed in"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/account").session(other)).andExpect(status().isUnauthorized());
        login(new MockHttpSession(), email, OLD_PASSWORD).andExpect(status().isUnauthorized());
        login(new MockHttpSession(), email, NEW_PASSWORD).andExpect(status().isNoContent());
        assertEquals(1, users.findByEmailIgnoreCase(email).orElseThrow().getSessionVersion());
        check(token).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("reset_link_used"));
    }

    @Test
    void currentSessionSurvivesRepeatedPasswordChanges() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String email = register(session);
        change(session, OLD_PASSWORD, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());
        change(session, NEW_PASSWORD, OLD_PASSWORD, OLD_PASSWORD).andExpect(status().isNoContent());
        mvc.perform(get("/api/account").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
        assertEquals(2, users.findByEmailIgnoreCase(email).orElseThrow().getSessionVersion());
    }

    @Test
    void incorrectCurrentPasswordAndConfirmationDoNotMutateCredentialsOrTokens() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String email = register(session);
        String hash = users.findByEmailIgnoreCase(email).orElseThrow().getPassword();
        String token = tokenFor(email);

        for (String incorrect : List.of("wrong", "я".repeat(50))) {
            change(session, incorrect, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.currentPassword").value("incorrect_password"));
        }
        change(session, OLD_PASSWORD, NEW_PASSWORD, "different").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.passwordConfirmation").value("password_mismatch"));
        change(session, OLD_PASSWORD, OLD_PASSWORD, OLD_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value("password_unchanged"));
        User unchanged = users.findByEmailIgnoreCase(email).orElseThrow();
        assertEquals(hash, unchanged.getPassword());
        assertEquals(0, unchanged.getSessionVersion());
        check(token).andExpect(status().isNoContent());
        mvc.perform(get("/api/account").session(session)).andExpect(status().isOk());
        login(new MockHttpSession(), email, OLD_PASSWORD).andExpect(status().isNoContent());
        login(new MockHttpSession(), email, NEW_PASSWORD).andExpect(status().isUnauthorized());
    }

    static Stream<Arguments> invalidPasswords() {
        return Stream.concat(
                Stream.of("1234567", "a".repeat(65), "я".repeat(37), "😀".repeat(19))
                        .map(password -> Arguments.of(password, "invalid_length")),
                Stream.of(" password123", "password123 ", "pass word123", "pass\tword123",
                                "pass\nword123", "pass\u00a0word123", "pass\ufeffword123")
                        .map(password -> Arguments.of(password, "password_whitespace")));
    }

    @ParameterizedTest
    @MethodSource("invalidPasswords")
    void samePasswordPolicyRejectsDirectRequestsInAllThreeFlows(String password, String error) throws Exception {
        String newEmail = email();
        json(post("/api/auth/register"), new MockHttpSession(), registration(newEmail, password))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value(error));
        assertFalse(users.existsByEmailIgnoreCase(newEmail));
        MockHttpSession session = new MockHttpSession();
        String email = register(session);
        String token = tokenFor(email);
        change(session, OLD_PASSWORD, password, password).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value(error));
        confirm(new MockHttpSession(), token, password, password).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value(error));
        check(token).andExpect(status().isNoContent());
        assertEquals(0, users.findByEmailIgnoreCase(email).orElseThrow().getSessionVersion());
        login(new MockHttpSession(), email, OLD_PASSWORD).andExpect(status().isNoContent());
    }

    static Stream<String> validPasswords() {
        return Stream.of("12345678", "a".repeat(64), "я".repeat(36), "😀".repeat(18));
    }

    @ParameterizedTest
    @MethodSource("validPasswords")
    void samePasswordBoundariesAreAcceptedInAllThreeFlows(String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        String email = email();
        json(post("/api/auth/register"), session, registration(email, password)).andExpect(status().isCreated());
        assertTrue(encoder.matches(password, users.findByEmailIgnoreCase(email).orElseThrow().getPassword()));
        change(session, password, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());
        String token = tokenFor(email);
        confirm(new MockHttpSession(), token, password, password).andExpect(status().isNoContent());
        login(new MockHttpSession(), email, password).andExpect(status().isNoContent());
    }

    @Test
    void missingAndBlankPasswordFieldsCannotBypassApi() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String email = register(session);
        for (String field : List.of("currentPassword", "password", "passwordConfirmation")) {
            for (String value : new String[]{null, "", "   ", "\u00a0".repeat(8)}) {
                Map<String, Object> body = new LinkedHashMap<>(Map.of(
                        "currentPassword", OLD_PASSWORD, "password", NEW_PASSWORD, "passwordConfirmation", NEW_PASSWORD));
                if (value == null) body.remove(field); else body.put(field, value);
                json(post("/api/account/password"), session, body).andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.fieldErrors." + field).value(
                                field.equals("currentPassword") && value != null && !value.isEmpty()
                                        ? "incorrect_password" : "required"));
            }
        }
        assertEquals(0, users.findByEmailIgnoreCase(email).orElseThrow().getSessionVersion());
        login(new MockHttpSession(), email, OLD_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void legacyCurrentPasswordIsNotValidatedAsANewPassword() throws Exception {
        for (String old : List.of("old", "legacy password", "\u00a0".repeat(8))) {
            MockHttpSession session = new MockHttpSession();
            String email = register(session);
            jdbc.update("update users set password = ? where email = ?", encoder.encode(old), email);
            change(session, old, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());
            login(new MockHttpSession(), email, NEW_PASSWORD).andExpect(status().isNoContent());
        }
    }

    @Test
    void nameRulesApplyToRegistrationAndProfileAfterTrimming() throws Exception {
        for (String invalid : List.of(" ", "\u00a0\ufeff", "a".repeat(101))) {
            String email = email();
            var body = registration(email, OLD_PASSWORD);
            body.put("name", invalid);
            json(post("/api/auth/register"), new MockHttpSession(), body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.name").value(invalid.length() > 100 ? "invalid_length" : "required"));
            assertFalse(users.existsByEmailIgnoreCase(email));
        }
        String email = email();
        var body = registration(email, OLD_PASSWORD);
        body.put("name", "  " + "я".repeat(100) + "  ");
        MockHttpSession session = new MockHttpSession();
        json(post("/api/auth/register"), session, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("я".repeat(100)));
        for (String invalid : List.of(" ", "\u00a0\ufeff", "a".repeat(101))) {
            json(patch("/api/account/name"), session, Map.of("name", invalid)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.name").value(invalid.length() > 100 ? "invalid_length" : "required"));
            assertEquals("я".repeat(100), users.findByEmailIgnoreCase(email).orElseThrow().getName());
        }
        json(patch("/api/account/name"), session, Map.of("name", " A ")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("A"));
    }

    @Test
    void sharedPhoneValidationRejectsApiBypassesAndPreservesPersonalData() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String email = register(session);
        json(patch("/api/account/phone"), session, Map.of("phoneCountry", "KG", "phone", "755123456"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phone").value("+996755123456"));
        for (var invalid : List.of(
                Map.of("phoneCountry", "US", "phone", "755123456"),
                Map.of("phoneCountry", "KG", "phone", "+998912345678"),
                Map.of("phoneCountry", "KG", "phone", "75512345"))) {
            json(patch("/api/account/phone"), session, invalid).andExpect(status().isBadRequest());
            User user = users.findByEmailIgnoreCase(email).orElseThrow();
            assertEquals("+996755123456", user.getPhone());
            assertEquals("Account Test", user.getName());
            String newEmail = email();
            var body = registration(newEmail, OLD_PASSWORD);
            body.putAll(invalid);
            json(post("/api/auth/register"), new MockHttpSession(), body).andExpect(status().isBadRequest());
            assertFalse(users.existsByEmailIgnoreCase(newEmail));
        }
    }

    @Test
    void ownRecoveryUsesOnlyAuthenticatedEmailEvenWhenAnotherAddressIsSubmitted() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String owner = register(session);
        String other = register(new MockHttpSession());
        json(post("/api/account/password-reset"), session, Map.of("email", other)).andExpect(status().isNoContent());
        ArgumentCaptor<User> recipient = ArgumentCaptor.forClass(User.class);
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mailer).send(recipient.capture(), token.capture(), any(Duration.class));
        assertEquals(owner, recipient.getValue().getEmail());
        confirm(new MockHttpSession(), token.getValue(), NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());
        login(new MockHttpSession(), owner, NEW_PASSWORD).andExpect(status().isNoContent());
        login(new MockHttpSession(), other, OLD_PASSWORD).andExpect(status().isNoContent());
        assertEquals(0, users.findByEmailIgnoreCase(other).orElseThrow().getSessionVersion());
    }

    @Test
    void publicRecoveryFromAnotherSessionTargetsOnlyTheAccountBoundToTheToken() throws Exception {
        MockHttpSession sessionA = new MockHttpSession();
        String emailA = register(sessionA);
        MockHttpSession sessionB = new MockHttpSession();
        String emailB = register(sessionB);
        json(post("/api/auth/password-reset"), sessionA, Map.of("email", emailB.toUpperCase()))
                .andExpect(status().isNoContent());
        ArgumentCaptor<User> recipient = ArgumentCaptor.forClass(User.class);
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mailer).send(recipient.capture(), token.capture(), any(Duration.class));
        assertEquals(emailB, recipient.getValue().getEmail());

        confirm(sessionA, token.getValue(), NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());
        mvc.perform(get("/api/account").session(sessionA)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(emailA));
        mvc.perform(get("/api/account").session(sessionB)).andExpect(status().isUnauthorized());
        login(new MockHttpSession(), emailA, OLD_PASSWORD).andExpect(status().isNoContent());
        login(new MockHttpSession(), emailA, NEW_PASSWORD).andExpect(status().isUnauthorized());
        login(new MockHttpSession(), emailB, OLD_PASSWORD).andExpect(status().isUnauthorized());
        login(new MockHttpSession(), emailB, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void accountPasswordEndpointsRequireAuthenticationAndCsrf() throws Exception {
        for (String path : List.of("/api/account/password", "/api/account/password-reset")) {
            json(post(path), new MockHttpSession(), Map.of()).andExpect(status().isUnauthorized());
            MockHttpSession session = new MockHttpSession();
            register(session);
            mvc.perform(post(path).session(session).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("csrf_invalid"));
        }
    }

    private String email() {
        String email = "account-rules-" + UUID.randomUUID() + "@example.com";
        emails.add(email);
        return email;
    }

    private String register(MockHttpSession session) throws Exception {
        String email = email();
        json(post("/api/auth/register"), session, registration(email, OLD_PASSWORD)).andExpect(status().isCreated());
        return email;
    }

    private Map<String, Object> registration(String email, String password) {
        return new LinkedHashMap<>(Map.of("name", "Account Test", "email", email,
                "password", password, "passwordConfirmation", password, "language", "ru"));
    }

    private String tokenFor(String email) throws Exception {
        String token = "account-" + UUID.randomUUID();
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8)));
        jdbc.update("insert into password_reset_tokens(user_id, token_hash, expires_at) values (?, ?, ?)",
                users.findByEmailIgnoreCase(email).orElseThrow().getId(), hash, OffsetDateTime.now().plusMinutes(30));
        return token;
    }

    private ResultActions change(MockHttpSession session, String current, String password, String confirmation) throws Exception {
        return json(post("/api/account/password"), session, Map.of("currentPassword", current,
                "password", password, "passwordConfirmation", confirmation));
    }

    private ResultActions confirm(MockHttpSession session, String token, String password, String confirmation) throws Exception {
        return json(post("/api/auth/password-reset/confirm"), session,
                Map.of("token", token, "password", password, "passwordConfirmation", confirmation));
    }

    private ResultActions check(String token) throws Exception {
        return json(post("/api/auth/password-reset/check"), new MockHttpSession(), Map.of("token", token));
    }

    private ResultActions login(MockHttpSession session, String email, String password) throws Exception {
        return mvc.perform(secured(post("/api/auth/login"), session)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).param("email", email).param("password", password));
    }

    private ResultActions json(MockHttpServletRequestBuilder request, MockHttpSession session, Map<String, ?> body) throws Exception {
        return mvc.perform(secured(request, session).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)));
    }

    private MockHttpServletRequestBuilder secured(MockHttpServletRequestBuilder request, MockHttpSession session) throws Exception {
        var result = mvc.perform(get("/api/csrf").session(session)).andExpect(status().isOk()).andReturn();
        JsonNode csrf = mapper.readTree(result.getResponse().getContentAsString());
        return request.session(session).header(csrf.get("headerName").asText(), csrf.get("token").asText());
    }
}
