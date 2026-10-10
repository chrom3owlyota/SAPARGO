 package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.service.TripService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TripControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TripService tripService;

    @Test
    void findMyTripsShouldRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/trips/my"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(tripService);
    }

    @Test
    void searchTripsShouldBeAccessibleWithoutAuthentication() throws Exception {
        when(tripService.search(any())).thenReturn(List.of());

        mockMvc.perform(get("/api/trips")
                        .param("fromLocalityKey", "bishkek")
                        .param("toLocalityKey", "naryn")
                        .param("departureDate", "2026-10-15"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        verify(tripService).search(any());
    }
}
