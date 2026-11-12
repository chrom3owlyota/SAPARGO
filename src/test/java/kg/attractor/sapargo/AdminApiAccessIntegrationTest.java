package kg.attractor.sapargo;

import kg.attractor.sapargo.models.enums.Language;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminApiAccessIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserService users;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;

    @Test
    void everyAdministrationEndpointRejectsGuestsUsersAndDrivers() throws Exception {
        String client = account(RoleName.CLIENT);
        String driver = account(RoleName.DRIVER);
        List<String> checked = new ArrayList<>();
        for (RequestMappingInfo info : mappings.getHandlerMethods().keySet()) {
            for (String pattern : info.getPatternValues()) {
                if (!pattern.startsWith("/api/admin/")) continue;
                String path = pattern.replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
                for (RequestMethod method : methods(info)) {
                    assertEquals(401, perform(method, path, null), method + " " + pattern + " as guest");
                    assertEquals(403, perform(method, path, client), method + " " + pattern + " as client");
                    assertEquals(403, perform(method, path, driver), method + " " + pattern + " as driver");
                    checked.add(method + " " + pattern);
                }
            }
        }
        assertTrue(checked.size() >= 30, "Administration endpoints found: " + checked);
    }

    private int perform(RequestMethod method, String path, String email) throws Exception {
        MockHttpServletRequestBuilder builder = request(HttpMethod.valueOf(method.name()), path)
                .contentType("application/json").content("{}");
        if (method != RequestMethod.GET) builder.with(csrf());
        if (email != null) builder.with(user(email));
        return mvc.perform(builder).andReturn().getResponse().getStatus();
    }

    private String account(RoleName role) {
        return users.create("Admin access " + role, "admin-access-" + UUID.randomUUID() + "@example.com",
                "unused", "+996700000005", Language.RU, role).getEmail();
    }

    private static List<RequestMethod> methods(RequestMappingInfo info) {
        var declared = info.getMethodsCondition().getMethods();
        return declared.isEmpty() ? List.of(RequestMethod.GET) : List.copyOf(declared);
    }
}
