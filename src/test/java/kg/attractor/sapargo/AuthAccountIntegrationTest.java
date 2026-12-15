package kg.attractor.sapargo;

import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.repository.UserRepository;
import kg.attractor.sapargo.repository.VehicleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItems;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthAccountIntegrationTest {
    private static final String PASSWORD = "Auth-test-12345";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private UserRepository users;
    @Autowired private VehicleRepository vehicles;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbc;

    private final List<String> testEmails = new ArrayList<>();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (String email : testEmails) {
            users.findByEmailIgnoreCase(email).ifPresent(user -> {
                jdbc.update("delete from vehicles where owner_id = ?", user.getId());
                jdbc.update("delete from user_roles where user_id = ?", user.getId());
                jdbc.update("delete from balance_operations where driver_id = ?", user.getId());
                jdbc.update("delete from driver_balances where driver_id = ?", user.getId());
                jdbc.update("delete from users where id = ?", user.getId());
            });
        }
    }

    @Test
    void registrationRequiresLanguageWithoutCreatingUserOrSessionAuthentication() throws Exception {
        for (String variant : List.of("missing", "null", "empty", "invalid")) {
            String email = email();
            Map<String, Object> request = registration(email, "ru");
            switch (variant) {
                case "missing" -> request.remove("language");
                case "null" -> request.put("language", null);
                case "empty" -> request.put("language", "");
                default -> request.put("language", "de");
            }
            MockHttpSession session = new MockHttpSession();
            json(post("/api/auth/register"), session, request)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("validation_failed"))
                    .andExpect(jsonPath("$.fieldErrors.language").exists());
            assertFalse(users.existsByEmailIgnoreCase(email));
            mvc.perform(get("/api/account").session(session)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void registrationRejectsNamesWithDigitsOrSymbolsWithoutCreatingUser() throws Exception {
        for (String name : List.of("123", "Айдана2", "!@?", "-Айдана", "Айдана--Мээрим")) {
            String email = email();
            Map<String, Object> request = registration(email, "ru");
            request.put("name", name);
            MockHttpSession session = new MockHttpSession();
            json(post("/api/auth/register"), session, request)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("validation_failed"))
                    .andExpect(jsonPath("$.fieldErrors.name").value("invalid"));
            assertFalse(users.existsByEmailIgnoreCase(email), name);
            mvc.perform(get("/api/account").session(session)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void registrationAcceptsRussianKyrgyzLatinAndCompoundNames() throws Exception {
        for (String name : List.of("Айдана", "Өмүр", "Aidan", "Айдана-Мээрим", "Айдана Мээрим")) {
            String email = email();
            Map<String, Object> request = registration(email, "ru");
            request.put("name", name);
            assertEquals(name, register(new MockHttpSession(), request).get("name").asText());
        }
    }

    @Test
    void nameChangeRejectsDigitsAndSymbols() throws Exception {
        MockHttpSession session = new MockHttpSession();
        register(session, registration(email(), "ru"));
        for (String name : List.of("Айдана2", "!@?")) {
            json(patch("/api/account/name"), session, Map.of("name", name))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors.name").value("invalid"));
        }
        json(patch("/api/account/name"), session, Map.of("name", "Өмүр"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Өмүр"));
    }

    @Test
    void registrationCreatesClientAndAuthenticatedSessionForEveryLanguage() throws Exception {
        for (String language : List.of("ru", "ky", "en")) {
            String email = email();
            MockHttpSession session = new MockHttpSession();
            json(post("/api/auth/register"), session, registration(email, language))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.roles", hasItems("CLIENT")))
                    .andExpect(jsonPath("$.vehicle").isEmpty())
                    .andExpect(jsonPath("$.password").doesNotExist())
                    .andExpect(jsonPath("$.passwordHash").doesNotExist());
            mvc.perform(get("/api/account").session(session))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.email").value(email))
                    .andExpect(jsonPath("$.language").value(language));
            var user = users.findByEmailIgnoreCase(email).orElseThrow();
            assertTrue(passwordEncoder.matches(PASSWORD, user.getPassword()));
            assertFalse(vehicles.existsByOwner_Id(user.getId()));
            assertAuthority(session, "ROLE_CLIENT");
        }
    }

    @Test
    void englishLanguageIsSavedInAccount() throws Exception {
        String email = email();
        MockHttpSession session = new MockHttpSession();
        json(post("/api/auth/register"), session, registration(email, "ru")).andExpect(status().isCreated());
        json(patch("/api/account/language"), session, Map.of("language", "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("en"));
        assertEquals(Language.EN, users.findByEmailIgnoreCase(email).orElseThrow().getLanguage());
        mvc.perform(get("/api/account").session(session))
                .andExpect(jsonPath("$.language").value("en"));
        json(patch("/api/account/language"), session, Map.of("language", "de"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidDriverRegistrationRollsBackAndCanBeRetried() throws Exception {
        String email = email();
        MockHttpSession session = new MockHttpSession();
        Map<String, Object> request = registration(email, "ky");
        Map<String, Object> vehicle = vehicle("PORTER");
        request.put("phone", "+996700123451");
        request.put("vehicle", vehicle);
        vehicle.put("bodyType", "CLOSED");

        json(post("/api/auth/register"), session, request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['vehicle.loadCapacityKg']").value("required"));
        assertFalse(users.existsByEmailIgnoreCase(email));
        mvc.perform(get("/api/account").session(session)).andExpect(status().isUnauthorized());

        vehicle.put("loadCapacityKg", 1500);
        json(post("/api/auth/register"), session, request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roles", hasItems("CLIENT", "DRIVER")))
                .andExpect(jsonPath("$.vehicle.type").value("PORTER"));
        var user = users.findByEmailIgnoreCase(email).orElseThrow();
        assertTrue(vehicles.existsByOwner_Id(user.getId()));
        assertAuthority(session, "ROLE_DRIVER");
    }

    @Test
    void driverRegistrationRejectsUnknownVehicleColor() throws Exception {
        String email = email();
        MockHttpSession session = new MockHttpSession();
        Map<String, Object> request = registration(email, "ru");
        Map<String, Object> vehicle = vehicle("CAR");
        vehicle.put("color", "Белый");
        request.put("phone", "+996700123454");
        request.put("vehicle", vehicle);

        json(post("/api/auth/register"), session, request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['vehicle.color']").value("invalid_color"));
        assertFalse(users.existsByEmailIgnoreCase(email));

        vehicle.put("color", "SILVER");
        json(post("/api/auth/register"), session, request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vehicle.color").value("SILVER"));
    }

    @Test
    void duplicateEmailReturnsFieldErrorWithoutAuthenticatingSecondSession() throws Exception {
        String email = email();
        register(new MockHttpSession(), registration(email, "ru"));
        MockHttpSession second = new MockHttpSession();
        json(post("/api/auth/register"), second, registration(email, "ky"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("email_taken"))
                .andExpect(jsonPath("$.fieldErrors.email").value("email_taken"));
        mvc.perform(get("/api/account").session(second)).andExpect(status().isUnauthorized());
        assertEquals(Language.RU, users.findByEmailIgnoreCase(email).orElseThrow().getLanguage());
        assertEquals(1L, jdbc.queryForObject("select count(*) from users where email = ?", Long.class, email));
    }

    @Test
    void loginRejectsWrongPasswordAndLogoutRemovesAuthentication() throws Exception {
        String email = email();
        register(new MockHttpSession(), registration(email, "ru"));
        MockHttpSession session = new MockHttpSession();
        mvc.perform(get("/api/account").session(session)).andExpect(status().isUnauthorized());
        mvc.perform(secured(post("/api/auth/login"), session)
                        .param("email", email).param("password", "wrong-password"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
        mvc.perform(get("/api/account").session(session)).andExpect(status().isUnauthorized());
        mvc.perform(secured(post("/api/auth/login"), session)
                        .param("email", email).param("password", PASSWORD))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/account").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
        mvc.perform(secured(post("/api/auth/logout"), session)).andExpect(status().isNoContent());
        assertTrue(session.isInvalid());
        mvc.perform(get("/api/account")).andExpect(status().isUnauthorized());
    }

    @Test
    void accountUpdatesUseSessionOwnerAndLeaveOtherAccountUnchanged() throws Exception {
        String firstEmail = email();
        String secondEmail = email();
        MockHttpSession first = new MockHttpSession();
        MockHttpSession second = new MockHttpSession();
        Map<String, Object> firstRequest = registration(firstEmail, "ru");
        firstRequest.put("phone", "+996700123452");
        firstRequest.put("vehicle", vehicle("CAR"));
        JsonNode firstAccount = register(first, firstRequest);
        JsonNode secondAccount = register(second, registration(secondEmail, "ru"));
        String firstId = firstAccount.get("id").asText();
        String secondId = secondAccount.get("id").asText();
        JsonNode firstBefore = account(first);
        assertNotEquals(firstId, secondId);

        json(patch("/api/account/{id}/phone", firstId), second, Map.of("phone", "+996700123453"))
                .andExpect(status().is4xxClientError());
        assertEquals(firstBefore, account(first));

        json(patch("/api/account/phone").param("userId", firstId).param("id", firstId),
                second, Map.of("phone", "+996700123453"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(secondId));
        json(patch("/api/account/language").param("userId", firstId).param("id", firstId),
                second, Map.of("language", "ky"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(secondId));
        Map<String, Object> secondVehicle = vehicle("CAR");
        json(post("/api/account/vehicle").param("ownerId", firstId).param("userId", firstId),
                second, secondVehicle)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.licensePlate").value(secondVehicle.get("licensePlate")));

        assertEquals(firstBefore, account(first));
        JsonNode secondAfter = account(second);
        assertEquals(secondId, secondAfter.get("id").asText());
        assertEquals("+996700123453", secondAfter.get("phone").asText());
        assertEquals("ky", secondAfter.get("language").asText());
        assertAuthority(second, "ROLE_DRIVER");
        mvc.perform(get("/api/account/vehicle").session(second))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(secondAfter.get("vehicle").get("id").asText()));
        var secondUser = users.findByEmailIgnoreCase(secondEmail).orElseThrow();
        assertEquals("+996700123453", secondUser.getPhone());
        assertEquals(Language.KY, secondUser.getLanguage());
        assertEquals(secondVehicle.get("licensePlate"),
                vehicles.findByOwner_Id(secondUser.getId()).orElseThrow().getLicensePlate());
        var firstUser = users.findByEmailIgnoreCase(firstEmail).orElseThrow();
        assertEquals("+996700123452", firstUser.getPhone());
        assertEquals(Language.RU, firstUser.getLanguage());
        assertEquals(firstBefore.get("vehicle").get("id").asText(),
                vehicles.findByOwner_Id(firstUser.getId()).orElseThrow().getId().toString());

        json(post("/api/account/vehicle"), second, vehicle("CAR"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("vehicle_already_exists"));
        mvc.perform(secured(post("/api/auth/logout"), second)).andExpect(status().isNoContent());
        MockHttpSession signedInAgain = new MockHttpSession();
        mvc.perform(secured(post("/api/auth/login"), signedInAgain)
                        .param("email", secondEmail).param("password", PASSWORD))
                .andExpect(status().isNoContent());
        assertEquals(secondAfter, account(signedInAgain));
        assertAuthority(signedInAgain, "ROLE_DRIVER");
        assertEquals(firstBefore, account(first));
    }

    private MockHttpServletRequestBuilder secured(MockHttpServletRequestBuilder request,
                                                  MockHttpSession session) throws Exception {
        var result = mvc.perform(get("/api/csrf").session(session))
                .andExpect(status().isOk()).andReturn();
        JsonNode csrf = mapper.readTree(result.getResponse().getContentAsString());
        return request.session(session).header(csrf.get("headerName").asText(), csrf.get("token").asText());
    }

    private ResultActions json(MockHttpServletRequestBuilder request, MockHttpSession session,
                               Map<String, Object> body) throws Exception {
        return mvc.perform(secured(request, session).contentType("application/json")
                .content(mapper.writeValueAsString(body)));
    }

    private JsonNode register(MockHttpSession session, Map<String, Object> body) throws Exception {
        var result = json(post("/api/auth/register"), session, body)
                .andExpect(status().isCreated()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode account(MockHttpSession session) throws Exception {
        var result = mvc.perform(get("/api/account").session(session))
                .andExpect(status().isOk()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString());
    }

    private void assertAuthority(MockHttpSession session, String authority) {
        var context = (SecurityContext) session.getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertNotNull(context);
        assertTrue(context.getAuthentication().getAuthorities().stream()
                .anyMatch(granted -> authority.equals(granted.getAuthority())));
    }

    private String email() {
        String email = "auth-test-" + UUID.randomUUID() + "@example.com";
        testEmails.add(email);
        return email;
    }

    private Map<String, Object> registration(String email, String language) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("name", "Auth Test");
        request.put("email", email);
        request.put("password", PASSWORD);
        request.put("passwordConfirmation", PASSWORD);
        request.put("language", language);
        return request;
    }

    private Map<String, Object> vehicle(String type) {
        Map<String, Object> vehicle = new LinkedHashMap<>();
        vehicle.put("type", type);
        vehicle.put("brand", "Test");
        vehicle.put("model", "Model");
        vehicle.put("licensePlate", TestPlates.random());
        vehicle.put("color", "WHITE");
        vehicle.put("passengerCapacity", 2);
        return vehicle;
    }
}
