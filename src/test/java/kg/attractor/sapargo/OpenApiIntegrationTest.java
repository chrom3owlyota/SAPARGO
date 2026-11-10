package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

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
