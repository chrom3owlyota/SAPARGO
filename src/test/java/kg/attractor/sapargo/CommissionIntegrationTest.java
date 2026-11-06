package kg.attractor.sapargo;

import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.repository.RoleRepository;
import kg.attractor.sapargo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CommissionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    private String email;

    @BeforeEach
    void account() {
        User admin = new User();
        email = "commission-" + UUID.randomUUID() + "@example.test";
        admin.setEmail(email);
        admin.setName("Администратор комиссий");
        admin.setPassword("unused-test-hash");
        admin.addRole(roles.findByRoleName(RoleName.ADMIN).orElseThrow());
        users.saveAndFlush(admin);
    }

    @Test
    void persistedSettingsSupportZeroDisableAndRestoreInheritance() throws Exception {
        setting("{\"scope\":\"GENERAL\",\"enabled\":true,\"percent\":3}");
        String vehicle = setting("{\"scope\":\"VEHICLE\",\"vehicleType\":\"PORTER\",\"enabled\":true,\"percent\":0}");
        calculate("0.00", "VEHICLE", true);
        setting("{\"scope\":\"VEHICLE\",\"vehicleType\":\"PORTER\",\"enabled\":false}");
        calculate("0.00", "VEHICLE", false);
        mvc.perform(delete("/api/admin/commissions/{id}", vehicle).with(csrf()).with(user(email)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/commissions/{id}", vehicle).with(user(email).roles("ADMIN")))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/commissions/{id}", vehicle).with(csrf()).with(user(email).roles("ADMIN")))
                .andExpect(status().isNoContent());
        calculate("0.02", "GENERAL", true);
        setting("{\"scope\":\"GENERAL\",\"enabled\":true,\"percent\":10}");
        calculate("0.05", "GENERAL", true);
    }

    private String setting(String body) throws Exception {
        var response = mvc.perform(put("/api/admin/commissions").with(csrf()).with(user(email).roles("ADMIN"))
                        .contentType("application/json").content(body))
                .andExpect(status().isOk()).andReturn().getResponse();
        return mapper.readTree(response.getContentAsString()).path("id").asText();
    }

    private void calculate(String expected, String scope, boolean enabled) throws Exception {
        mvc.perform(get("/api/admin/commissions/calculate").with(user(email).roles("ADMIN"))
                        .param("serviceType", "CARGO").param("vehicleType", "PORTER").param("amount", "0.50"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.commission").value(Double.parseDouble(expected)))
                .andExpect(jsonPath("$.appliedScope").value(scope))
                .andExpect(jsonPath("$.enabled").value(enabled));
    }
}
