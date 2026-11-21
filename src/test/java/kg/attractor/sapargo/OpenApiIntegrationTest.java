package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OpenApiIntegrationTest {
    private static final String PASSWORD = "Swagger-test-12345";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private PasswordEncoder passwords;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void guestCanOpenSwaggerAndItsResources() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui/index.html"));
        mvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"swagger-ui\"")));
        mvc.perform(get("/swagger-ui/swagger-ui.css")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui/swagger-ui-bundle.js")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui/swagger-initializer.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("requestInterceptor: async")))
                .andExpect(content().string(containsString("../api/csrf")));
        mvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("/v3/api-docs"));
        mvc.perform(get("/v3/api-docs.yaml")).andExpect(status().isOk());
    }

    @Test
    void schemaDescribesRealAuthenticationAndApiRequests() throws Exception {
        JsonNode api = mapper.readTree(mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals("/", api.at("/servers/0/url").asText());
        assertEquals("cookie", api.at("/components/securitySchemes/session/in").asText());
        assertEquals("JSESSIONID", api.at("/components/securitySchemes/session/name").asText());
        assertTrue(api.at("/security/0").has("session"));

        JsonNode paths = api.path("paths");
        JsonNode login = paths.path("/api/auth/login").path("post");
        JsonNode form = login.path("requestBody").path("content")
                .path("application/x-www-form-urlencoded").path("schema");
        assertTrue(form.path("properties").has("email"));
        assertTrue(form.path("properties").has("password"));
        assertFalse(form.path("properties").has("username"));
        assertEquals(mapper.readTree("[\"email\",\"password\"]"), form.path("required"));
        assertTrue(login.path("responses").has("204"));
        assertTrue(login.path("responses").has("401"));
        assertTrue(login.path("responses").has("403"));
        assertEquals(0, login.path("security").size());
        assertTrue(paths.path("/api/auth/logout").path("post").path("responses").has("204"));
        assertEquals(0, paths.path("/api/csrf").path("get").path("parameters").size());
        assertTrue(paths.path("/api/trips").path("get").has("security"));
        assertEquals(0, paths.path("/api/trips").path("get").path("security").size());
        assertFalse(paths.path("/api/admin/commissions").path("get").has("security"));
        assertFalse(paths.has("/error"));

        JsonNode trip = api.path("components").path("schemas").path("TripCreateRequest");
        assertEquals("date-time", trip.path("properties").path("departureAt").path("format").asText());
        assertTrue(trip.path("required").toString().contains("departureAt"));
        JsonNode upload = paths.path("/api/photos").path("post").path("requestBody").path("content");
        assertTrue(upload.has("multipart/form-data"));
    }

    @Test
    void schemaKeepsAutomaticPromotionPaymentsAndRemovesManualActivation() throws Exception {
        JsonNode paths = getJson("/v3/api-docs").path("paths");
        assertTrue(paths.path("/api/promotions/{id}/payments").has("post"));
        assertTrue(paths.path("/api/promotions/{id}/payments").has("get"));
        assertTrue(paths.path("/api/promotions/payments").has("post"));
        assertTrue(paths.path("/api/admin/promotions/{id}").has("get"));
        assertTrue(paths.path("/api/admin/promotions/{id}/payments").has("get"));
        assertFalse(paths.has("/api/admin/promotions/{id}/activate"));
        assertFalse(paths.path("/api/admin/promotions").path("get").toString().contains("AWAITING_ACTIVATION"));
        JsonNode payment = paths.path("/api/promotions/{id}/payments").path("post")
                .at("/requestBody/content/application~1json/schema/$ref");
        assertEquals("#/components/schemas/PromotionPaymentRequest", payment.asText());
    }

    @Test
    void schemaListsEveryApiMappingIncludingSecurityFilterEndpoints(
            @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings)
            throws Exception {
        Set<String> expected = new HashSet<>(List.of("POST /api/auth/login", "POST /api/auth/logout"));
        mappings.getHandlerMethods().keySet().forEach(mapping -> {
            for (String path : mapping.getPatternValues()) {
                if (path.startsWith("/api/")) {
                    mapping.getMethodsCondition().getMethods().forEach(method -> expected.add(method + " " + path));
                }
            }
        });
        JsonNode paths = mapper.readTree(mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).path("paths");
        Set<String> documented = new HashSet<>();
        paths.properties().forEach(path -> path.getValue().propertyNames().stream()
                .filter(List.of("get", "post", "put", "patch", "delete", "head", "options", "trace")::contains)
                .forEach(method -> {
                    String endpoint = method.toUpperCase(Locale.ROOT) + " " + path.getKey();
                    documented.add(endpoint);
                    JsonNode operation = path.getValue().path(method);
                    assertFalse(operation.path("summary").asText("").isBlank(), endpoint);
                    assertFalse(operation.path("description").asText("").isBlank(), endpoint);
                    assertTrue(operation.path("responses").propertyNames().stream()
                            .anyMatch(code -> code.startsWith("2")), endpoint);
                }));
        assertEquals(expected, documented);
    }

    @Test
    void schemaDescribesBothFirstAndRepeatedWrites() throws Exception {
        JsonNode paths = mapper.readTree(mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).path("paths");
        for (String path : List.of("/api/admin/balances/{driverId}/top-ups",
                "/api/admin/balances/{driverId}/adjustments", "/api/chats/{type}/{orderId}/messages")) {
            JsonNode responses = paths.path(path).path("post").path("responses");
            for (String code : List.of("200", "201")) {
                assertTrue(responses.path(code).path("content").size() > 0, path + " " + code);
            }
        }
        JsonNode formats = paths.path("/api/complaints").path("post").path("requestBody").path("content");
        assertTrue(formats.has("application/json"));
        assertTrue(formats.has("multipart/form-data"));
    }

    @Test
    void accountAndCountryExamplesMatchThePublicApi() throws Exception {
        JsonNode docs = getJson("/v3/api-docs");
        JsonNode schemas = docs.at("/components/schemas");
        JsonNode rules = getJson("/api/auth/rules");
        JsonNode properties = schemas.at("/AccountRulesResponse/properties");
        assertEquals(new HashSet<>(rules.propertyNames()), new HashSet<>(properties.propertyNames()));
        assertEquals(rules.path("nameMinLength"), schemas.at("/NameUpdateRequest/properties/name/minLength"));
        rules.properties().forEach(field ->
                assertEquals(field.getValue(), properties.path(field.getKey()).path("example"), field.getKey()));

        JsonNode example = schemas.at("/CountryResponse/example");
        assertTrue(getJson("/api/phone-countries").valueStream().anyMatch(example::equals));
        for (String model : List.of("PasswordChangeRequest", "PasswordResetConfirmRequest")) {
            JsonNode request = schemas.path(model).path("example");
            String password = request.path("password").asText();
            assertEquals(password, request.path("passwordConfirmation").asText());
            assertTrue(password.length() >= rules.path("passwordMinLength").asInt());
            assertTrue(password.length() <= rules.path("passwordMaxLength").asInt());
        }
    }

    @Test
    void jsonRequestExamplesContainAllRequiredFields() throws Exception {
        JsonNode api = getJson("/v3/api-docs");
        JsonNode models = api.at("/components/schemas");
        for (String name : List.of("TripCreateRequest", "SeatsUpdateRequest")) {
            JsonNode seats = models.path(name).at("/properties/offeredSeats");
            assertEquals("integer", seats.path("type").asText());
            assertEquals("int32", seats.path("format").asText());
        }
        api.path("paths").properties().forEach(path -> path.getValue().properties().forEach(method -> {
            JsonNode body = method.getValue().at("/requestBody/content/application~1json/schema");
            if (body.isMissingNode()) return;
            String ref = body.path("$ref").asText();
            JsonNode model = models.path(ref.substring(ref.lastIndexOf('/') + 1));
            JsonNode example = model.path("example");
            String label = method.getKey() + " " + path.getKey();
            assertTrue(example.isObject(), label);
            model.path("required").forEach(field -> assertTrue(example.hasNonNull(field.asText()), label));
            example.propertyNames().forEach(name -> assertTrue(model.path("properties").has(name), label + " " + name));
        }));
    }

    @Test
    void responseExamplesMatchHttpStatusAndMediaTypes() throws Exception {
        JsonNode paths = getJson("/v3/api-docs").path("paths");
        paths.properties().forEach(path -> path.getValue().properties().forEach(method ->
                method.getValue().path("responses").properties().forEach(entry -> {
                    String status = entry.getKey();
                    String label = path.getKey() + " " + method.getKey() + " " + status;
                    JsonNode content = entry.getValue().path("content");
                    if (status.startsWith("4") || status.startsWith("5")) {
                        assertEquals("#/components/schemas/ApiErrorResponse",
                                content.at("/application~1json/schema/$ref").asText(), label);
                        JsonNode error = content.at("/application~1json/example");
                        assertEquals(Integer.parseInt(status), error.path("status").asInt(), label);
                        assertFalse(error.path("code").asText("").isBlank(), label);
                    } else if (status.equals("204")) {
                        assertTrue(content.isMissingNode(), label);
                    } else if (!content.isMissingNode()) {
                        Set<String> types = path.getKey().equals("/api/photos/{photoId}/content")
                                ? Set.of("image/png", "image/jpeg", "image/webp") : Set.of("application/json");
                        assertEquals(types, new HashSet<>(content.propertyNames()), label);
                    }
                })));
        JsonNode documented = paths.path("/api/account").path("get").path("responses").path("401")
                .at("/content/application~1json/example");
        JsonNode actual = mapper.readTree(mvc.perform(get("/api/account"))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsByteArray());
        assertEquals(actual, documented);

        String absentPhoto = "/api/photos/" + UUID.randomUUID() + "/content";
        JsonNode missing = mapper.readTree(mvc.perform(get(absentPhoto))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsByteArray());
        assertEquals(missing, paths.path("/api/photos/{photoId}/content").path("get").path("responses")
                .path("404").at("/content/application~1json/example"));
    }

    private JsonNode getJson(String path) throws Exception {
        return mapper.readTree(mvc.perform(get(path)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
    }

    @Test
    void sessionLoginLogoutAndCsrfWorkForEachRoleWithoutOpeningAdminApi() throws Exception {
        mvc.perform(get("/api/account")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/commissions")).andExpect(status().isUnauthorized());

        for (RoleName role : new RoleName[]{RoleName.CLIENT, RoleName.DRIVER, RoleName.ADMIN}) {
            User user = new User();
            user.setName("Swagger test");
            user.setEmail("swagger-" + UUID.randomUUID() + "@example.test");
            user.setPassword(passwords.encode(PASSWORD));
            user.addRole(roles.findByRoleName(role).orElseThrow());
            users.saveAndFlush(user);

            MockHttpSession session = new MockHttpSession();
            JsonNode beforeLogin = csrf(session);
            mvc.perform(post("/api/auth/login").session(session)
                            .param("email", user.getEmail()).param("password", PASSWORD))
                    .andExpect(status().isForbidden());
            mvc.perform(withToken(post("/api/auth/login"), session, beforeLogin)
                            .param("email", user.getEmail()).param("password", "wrong"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(withToken(post("/api/auth/login"), session, csrf(session))
                            .param("email", user.getEmail()).param("password", PASSWORD))
                    .andExpect(status().isNoContent());
            mvc.perform(get("/api/account").session(session))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(user.getEmail()));
            mvc.perform(get("/api/admin/commissions").session(session))
                    .andExpect(status().is(role == RoleName.ADMIN ? 200 : 403));

            mvc.perform(withToken(patch("/api/account/name"), session, beforeLogin)
                            .contentType("application/json").content("{\"name\":\"Changed\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(withToken(patch("/api/account/name"), session, csrf(session))
                            .contentType("application/json").content("{\"name\":\"Changed\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Changed"));
            mvc.perform(withToken(post("/api/auth/logout"), session, csrf(session)))
                    .andExpect(status().isNoContent());
            assertTrue(session.isInvalid());
            mvc.perform(get("/api/account")).andExpect(status().isUnauthorized());
        }
    }

    private JsonNode csrf(MockHttpSession session) throws Exception {
        return mapper.readTree(mvc.perform(get("/api/csrf").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request,
                                                   MockHttpSession session, JsonNode token) {
        return request.session(session).header(token.path("headerName").asText(), token.path("token").asText());
    }
}
