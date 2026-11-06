package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.service.impl.PasswordResetMailer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mock.web.MockHttpSession;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PasswordResetIntegrationTest {
    private static final String OLD_PASSWORD = "Reset-old-12345";
    private static final String NEW_PASSWORD = "Reset-new-67890";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private UserRepository users;
    @Autowired private JdbcTemplate jdbc;

    @MockitoBean private PasswordResetMailer mailer;

    private final List<String> testEmails = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (String email : testEmails) {
            users.findByEmailIgnoreCase(email).ifPresent(user -> {
                jdbc.update("delete from password_reset_tokens where user_id = ?", user.getId());
                jdbc.update("delete from user_roles where user_id = ?", user.getId());
                jdbc.update("delete from balance_operations where driver_id = ?", user.getId());
                jdbc.update("delete from driver_balances where driver_id = ?", user.getId());
                jdbc.update("delete from users where id = ?", user.getId());
            });
        }
    }

    @Test
    void unknownAndExistingEmailGetSameResponse() throws Exception {
        String email = registerUser(new MockHttpSession());

        requestReset("missing-" + UUID.randomUUID() + "@example.com").andExpect(status().isNoContent());
        verify(mailer, never()).send(any(User.class), any(String.class), any(Duration.class));

        requestReset(email).andExpect(status().isNoContent());
        verify(mailer, times(1)).send(any(User.class), any(String.class), any(Duration.class));
    }

    @Test
    void resetChangesPasswordAndEndsAllSessions() throws Exception {
        MockHttpSession registered = new MockHttpSession();
        String email = registerUser(registered);
        MockHttpSession loggedIn = new MockHttpSession();
        login(loggedIn, email, OLD_PASSWORD).andExpect(status().isNoContent());

        String token = requestAndCaptureToken(email);
        check(token).andExpect(status().isNoContent());
        check(token).andExpect(status().isNoContent());
        confirm(token, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        mvc.perform(get("/api/account").session(registered)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/account").session(loggedIn)).andExpect(status().isUnauthorized());
        login(new MockHttpSession(), email, OLD_PASSWORD).andExpect(status().isUnauthorized());

        MockHttpSession fresh = new MockHttpSession();
        login(fresh, email, NEW_PASSWORD).andExpect(status().isNoContent());
        mvc.perform(get("/api/account").session(fresh))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void usedAndEarlierLinksStopWorking() throws Exception {
        String email = registerUser(new MockHttpSession());
        String token = requestAndCaptureToken(email);
        String earlier = insertToken(email, OffsetDateTime.now().plusMinutes(20));

        confirm(token, NEW_PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());

        check(token).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("reset_link_used"));
        confirm(token, OLD_PASSWORD, OLD_PASSWORD)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("reset_link_used"));
        check(earlier).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("reset_link_used"));
        login(new MockHttpSession(), email, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void expiredLinkDoesNotChangePassword() throws Exception {
        String email = registerUser(new MockHttpSession());
        String token = requestAndCaptureToken(email);
        jdbc.update("update password_reset_tokens set expires_at = ? where token_hash = ?",
                OffsetDateTime.now().minusMinutes(1), hash(token));

        check(token).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("reset_link_expired"));
        confirm(token, NEW_PASSWORD, NEW_PASSWORD)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("reset_link_expired"));
        login(new MockHttpSession(), email, OLD_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void unknownLinkIsRejected() throws Exception {
        check("unknown-" + UUID.randomUUID())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("reset_link_invalid"));
        confirm("unknown-" + UUID.randomUUID(), NEW_PASSWORD, NEW_PASSWORD)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("reset_link_invalid"));
    }

    @Test
    void passwordErrorsAreShownOnFieldsAndKeepLinkUsable() throws Exception {
        String email = registerUser(new MockHttpSession());
        String token = requestAndCaptureToken(email);

        confirm(token, NEW_PASSWORD, NEW_PASSWORD + "x")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.passwordConfirmation").value("password_mismatch"));
        confirm(token, "short", "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value("invalid_length"));

        check(token).andExpect(status().isNoContent());
        login(new MockHttpSession(), email, OLD_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void requestsAreLimitedPerEmailOnServer() throws Exception {
        String email = registerUser(new MockHttpSession());
        requestReset(email).andExpect(status().isNoContent());
        requestReset(email.toUpperCase())
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("too_many_requests"));
        verify(mailer, times(1)).send(any(User.class), any(String.class), any(Duration.class));

        String unknown = "missing-" + UUID.randomUUID() + "@example.com";
        requestReset(unknown).andExpect(status().isNoContent());
        requestReset(unknown).andExpect(status().isTooManyRequests());
    }

    @Test
    void failedEmailKeepsOldPasswordAndDisablesLink() throws Exception {
        String email = registerUser(new MockHttpSession());
        doThrow(new MailSendException("smtp unavailable"))
                .when(mailer).send(any(User.class), any(String.class), any(Duration.class));

        requestReset(email).andExpect(status().isNoContent());
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mailer).send(any(User.class), token.capture(), any(Duration.class));

        check(token.getValue()).andExpect(status().isBadRequest());
        login(new MockHttpSession(), email, OLD_PASSWORD).andExpect(status().isNoContent());
        assertEquals(0, users.findByEmailIgnoreCase(email).orElseThrow().getSessionVersion());
    }

    private String requestAndCaptureToken(String email) throws Exception {
        requestReset(email).andExpect(status().isNoContent());
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mailer).send(any(User.class), token.capture(), any(Duration.class));
        return token.getValue();
    }

    private String insertToken(String email, OffsetDateTime expiresAt) throws Exception {
        String token = "manual-" + UUID.randomUUID();
        UUID userId = users.findByEmailIgnoreCase(email).orElseThrow().getId();
        jdbc.update("insert into password_reset_tokens (user_id, token_hash, expires_at) values (?, ?, ?)",
                userId, hash(token), expiresAt);
        return token;
    }

    private ResultActions requestReset(String email) throws Exception {
        return json(post("/api/auth/password-reset"), new MockHttpSession(), Map.of("email", email));
    }

    private ResultActions check(String token) throws Exception {
        return json(post("/api/auth/password-reset/check"), new MockHttpSession(), Map.of("token", token));
    }

    private ResultActions confirm(String token, String password, String confirmation) throws Exception {
        return json(post("/api/auth/password-reset/confirm"), new MockHttpSession(), Map.of(
                "token", token, "password", password, "passwordConfirmation", confirmation));
    }

    private ResultActions login(MockHttpSession session, String email, String password) throws Exception {
        return mvc.perform(secured(post("/api/auth/login"), session)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", email)
                .param("password", password));
    }

    private String registerUser(MockHttpSession session) throws Exception {
        String email = "reset-test-" + UUID.randomUUID() + "@example.com";
        testEmails.add(email);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "Reset Test");
        body.put("email", email);
        body.put("password", OLD_PASSWORD);
        body.put("passwordConfirmation", OLD_PASSWORD);
        body.put("language", "ru");
        json(post("/api/auth/register"), session, body).andExpect(status().isCreated());
        return email;
    }

    private ResultActions json(MockHttpServletRequestBuilder request, MockHttpSession session,
                               Map<String, ?> body) throws Exception {
        return mvc.perform(secured(request, session).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)));
    }

    private MockHttpServletRequestBuilder secured(MockHttpServletRequestBuilder request,
                                                  MockHttpSession session) throws Exception {
        var result = mvc.perform(get("/api/csrf").session(session))
                .andExpect(status().isOk()).andReturn();
        JsonNode csrf = mapper.readTree(result.getResponse().getContentAsString());
        return request.session(session).header(csrf.get("headerName").asText(), csrf.get("token").asText());
    }

    private static String hash(String token) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
    }
}