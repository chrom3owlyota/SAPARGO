package kg.attractor.sapargo;

import jakarta.servlet.http.Cookie;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.autoconfigure.exclude=")
@AutoConfigureMockMvc
class PersistentSessionIntegrationTest {
    private static final String PASSWORD = "SessionPass2026";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired FindByIndexNameSessionRepository<?> sessions;

    private UUID userId;

    @AfterEach
    void cleanup() {
        if (userId == null) return;
        jdbc.update("delete from spring_session where principal_name = (select email from users where id = ?)", userId);
        jdbc.update("delete from user_roles where user_id = ?", userId);
        jdbc.update("delete from users where id = ?", userId);
    }

    @Test
    void signedInSessionIsStoredInDatabaseAndEndsOnLogout() throws Exception {
        String email = "session-" + UUID.randomUUID() + "@example.test";
        User user = new User();
        user.setName("Session User");
        user.setEmail(email);
        user.setPassword(encoder.encode(PASSWORD));
        user.addRole(roles.findByRoleName(RoleName.CLIENT).orElseThrow());
        userId = users.saveAndFlush(user).getId();

        Visitor visitor = new Visitor();
        mvc.perform(get("/api/account")).andExpect(status().isUnauthorized());
        visitor.csrf();
        mvc.perform(post("/api/auth/login").cookie(visitor.cookie()).header(visitor.header, visitor.token)
                        .param("email", email).param("password", PASSWORD))
                .andDo(visitor::remember)
                .andExpect(status().isNoContent());

        assertEquals(1, sessions.findByPrincipalName(email).size(), "Session is stored in PostgreSQL");
        Integer attributes = jdbc.queryForObject("""
                select count(*) from spring_session_attributes a join spring_session s
                  on s.primary_id = a.session_primary_id
                where s.principal_name = ? and a.attribute_name = 'SPRING_SECURITY_CONTEXT'""", Integer.class, email);
        assertEquals(1, attributes);

        mvc.perform(get("/api/account").cookie(visitor.cookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));

        visitor.csrf();
        mvc.perform(patch("/api/account/language").cookie(visitor.cookie())
                        .contentType("application/json").content("{\"language\":\"ky\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("csrf_invalid"));
        mvc.perform(patch("/api/account/language").cookie(visitor.cookie()).header(visitor.header, visitor.token)
                        .contentType("application/json").content("{\"language\":\"ky\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/users").cookie(visitor.cookie())).andExpect(status().isForbidden());

        mvc.perform(post("/api/auth/logout").cookie(visitor.cookie()).header(visitor.header, visitor.token))
                .andExpect(status().is2xxSuccessful());
        assertTrue(sessions.findByPrincipalName(email).isEmpty(), "Logout removes the stored session");
        mvc.perform(get("/api/account").cookie(visitor.cookie())).andExpect(status().isUnauthorized());
    }

    private class Visitor {
        private String session;
        private String header;
        private String token;

        Cookie[] cookie() {
            return session == null ? new Cookie[0] : new Cookie[]{new Cookie("JSESSIONID", session)};
        }

        void remember(MvcResult result) {
            Cookie cookie = result.getResponse().getCookie("JSESSIONID");
            if (cookie != null) session = cookie.getValue();
        }

        void csrf() throws Exception {
            var request = get("/api/csrf");
            if (session != null) request.cookie(cookie());
            MvcResult result = mvc.perform(request).andExpect(status().isOk()).andReturn();
            remember(result);
            Map<?, ?> body = json.readValue(result.getResponse().getContentAsString(), Map.class);
            header = String.valueOf(body.get("headerName"));
            token = String.valueOf(body.get("token"));
            assertNotNull(session, "Session cookie is issued");
        }
    }
}
