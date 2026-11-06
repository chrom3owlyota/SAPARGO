package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.service.CommissionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CommissionController.class)
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class CommissionControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean CommissionService commissions;

    @Test
    void unauthenticatedUsersCannotReadOrModifySettings() throws Exception {
        mvc.perform(get("/api/admin/commissions")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/admin/commissions").with(csrf()).contentType("application/json")
                .content("{\"scope\":\"GENERAL\",\"enabled\":true,\"percent\":3}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(commissions);
    }

    @Test
    @WithMockUser
    void regularUsersCannotReadOrModifySettings() throws Exception {
        mvc.perform(get("/api/admin/commissions")).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/commissions").with(csrf()).contentType("application/json")
                .content("{\"scope\":\"GENERAL\",\"enabled\":true,\"percent\":3}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(commissions);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReadAndNeedsCsrfToModify() throws Exception {
        when(commissions.listSettings()).thenReturn(List.of());
        mvc.perform(get("/api/admin/commissions")).andExpect(status().isOk());
        mvc.perform(put("/api/admin/commissions").contentType("application/json")
                .content("{\"scope\":\"GENERAL\",\"enabled\":true,\"percent\":3}"))
                .andExpect(status().isForbidden());
        verify(commissions).listSettings();
        verify(commissions, never()).upsert(any());
    }
}
