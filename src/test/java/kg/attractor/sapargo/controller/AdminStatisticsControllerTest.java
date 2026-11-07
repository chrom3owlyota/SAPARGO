package kg.attractor.sapargo.controller;
import kg.attractor.sapargo.config.*;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.repository.AdminStatisticsRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.*;
@WebMvcTest(AdminStatisticsController.class)
@Import({SecurityConfig.class,SecurityErrorWriter.class,ApiExceptionHandler.class})
class AdminStatisticsControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean AdminStatisticsRepository statistics;
    @Test void guestDenied() throws Exception {
        mvc.perform(get("/api/admin/statistics")).andExpect(status().isUnauthorized());
        verifyNoInteractions(statistics);
    }
    @Test @WithMockUser(roles="DRIVER") void userDenied() throws Exception {
        mvc.perform(get("/api/admin/statistics")).andExpect(status().isForbidden());
        verifyNoInteractions(statistics);
    }
    @Test @WithMockUser(roles="ADMIN") void adminAndInvalidPeriods() throws Exception {
        mvc.perform(get("/api/admin/statistics")).andExpect(status().isOk());
        verify(statistics).read(any()); clearInvocations(statistics);
        mvc.perform(get("/api/admin/statistics").param("period","bad")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/statistics").param("period","custom")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/statistics").param("start","invalid")).andExpect(status().isBadRequest());
        verifyNoInteractions(statistics);
    }
}
