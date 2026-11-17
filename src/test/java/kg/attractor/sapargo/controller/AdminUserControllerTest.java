package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.dto.AdminUserResponse;
import kg.attractor.sapargo.dto.AdminUserSummaryResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.models.enums.RoleName;
import kg.attractor.sapargo.service.AdminUserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminUserController.class)
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class AdminUserControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean AdminUserService adminUsers;

    @Test
    void guestAndRegularUsersCannotUseAdminApi() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("authentication_required"));
        mvc.perform(get("/api/admin/users/{id}", id))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(adminUsers);
    }

    @Test
    @WithMockUser(roles = {"CLIENT", "DRIVER"})
    void regularUserGetsForbidden() throws Exception {
        mvc.perform(get("/api/admin/users"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
        mvc.perform(get("/api/admin/users/{id}", UUID.randomUUID()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(adminUsers);
    }

    @Test
    void guestIsSentToLoginFromAdminPages() throws Exception {
        mvc.perform(get("/admin.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/auth.html?mode=login&next=%2Fadmin.html"));
        mvc.perform(get("/admin-user.html?id=42"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/auth.html?mode=login&next=%2Fadmin-user.html%3Fid%3D42"));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void regularUserIsSentHomeFromAdminPages() throws Exception {
        mvc.perform(get("/admin.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
        mvc.perform(get("/admin-user.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminOpensPages() throws Exception {
        mvc.perform(get("/admin.html")).andExpect(status().isOk());
        mvc.perform(get("/admin-user.html")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminSearchesUsersWithoutSecrets() throws Exception {
        UUID id = UUID.randomUUID();
        OffsetDateTime created = OffsetDateTime.of(2026, 10, 20, 10, 0, 0, 0, ZoneOffset.ofHours(6));
        when(adminUsers.search("Асан", null, 1, 10)).thenReturn(new PageResponse<>(List.of(
                new AdminUserSummaryResponse(id, "Асан", "asan@example.com", "+996700123456",
                        List.of(RoleName.CLIENT, RoleName.DRIVER), true, created)), 1, 10, 11));

        mvc.perform(get("/api/admin/users").param("q", "Асан").param("page", "1").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.items[0].email").value("asan@example.com"))
                .andExpect(jsonPath("$.items[0].phone").value("+996700123456"))
                .andExpect(jsonPath("$.items[0].roles[1]").value("DRIVER"))
                .andExpect(jsonPath("$.items[0].hasVehicle").value(true))
                .andExpect(jsonPath("$.items[0].password").doesNotExist())
                .andExpect(jsonPath("$.totalElements").value(11));
        verify(adminUsers).search("Асан", null, 1, 10);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminOpensUserWithoutVehicleAndMissingUserIsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        UUID missing = UUID.randomUUID();
        OffsetDateTime time = OffsetDateTime.of(2026, 10, 20, 10, 0, 0, 0, ZoneOffset.ofHours(6));
        when(adminUsers.findById(id)).thenReturn(new AdminUserResponse(id, "Клиент", "client@example.com", null,
                List.of(RoleName.CLIENT), "ky", time, time, null));
        when(adminUsers.findById(missing)).thenThrow(new ApiException(HttpStatus.NOT_FOUND, "not_found"));

        mvc.perform(get("/api/admin/users/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("ky"))
                .andExpect(jsonPath("$.vehicle").isEmpty())
                .andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(get("/api/admin/users/{id}", missing))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_found"));
        mvc.perform(get("/api/admin/users/{id}", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminApiHasNoWriteOperations() throws Exception {
        mvc.perform(post("/api/admin/users/{id}", UUID.randomUUID())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(adminUsers);
    }
}
