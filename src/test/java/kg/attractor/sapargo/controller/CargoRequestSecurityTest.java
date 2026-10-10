package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.service.CargoRequestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.verifyNoInteractions;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CargoRequestSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CargoRequestService cargoRequestService;

    @Test
    void searchShouldBeAccessibleWithoutAuthentication() throws Exception {
        when(cargoRequestService.search(any())).thenReturn(java.util.List.of());

        mockMvc.perform(get("/api/cargo-requests/search")
                        .param("fromLocalityKey", "bishkek")
                        .param("toLocalityKey", "naryn")
                        .param("departureDate", "2026-10-13")
                        .param("vehicleType", "PORTER"))
                .andExpect(status().isOk());
    }

    @Test
    void createShouldRequireAuthentication() throws Exception {
        mockMvc.perform(post("/api/cargo-requests")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void searchShouldRejectMissingVehicleType() throws Exception {
        mockMvc.perform(get("/api/cargo-requests/search")
                        .param("fromLocalityKey", "bishkek")
                        .param("toLocalityKey", "naryn")
                        .param("departureDate", "2026-10-13"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void findMyRequestsShouldRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/cargo-requests/my"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(cargoRequestService);
    }
}
