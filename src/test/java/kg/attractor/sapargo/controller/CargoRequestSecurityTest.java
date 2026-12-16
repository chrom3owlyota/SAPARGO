package kg.attractor.sapargo.controller;
import kg.attractor.sapargo.config.*;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.service.CargoRequestService;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@WebMvcTest(CargoRequestController.class)
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class CargoRequestSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean PublicationService publications;
    @MockitoBean CargoRequestService cargoRequests;
    @Test void feedIsPublicAndFiltersAreOptional() throws Exception {
        when(publications.searchCargo(null, null, null, null, null, 0, 20)).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));
        mvc.perform(get("/api/cargo-requests"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.totalElements").value(0));
        verify(publications).searchCargo(null, null, null, null, null, 0, 20);
    }
    @Test void personalListRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/my/cargo-requests")).andExpect(status().isUnauthorized());
        verifyNoInteractions(publications);
    }
    @Test void creationRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/cargo-requests").with(csrf()).contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(publications);
    }
}