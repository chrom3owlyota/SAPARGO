package kg.attractor.sapargo.controller;
import kg.attractor.sapargo.config.*;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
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
@WebMvcTest(TripController.class)
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class TripControllerSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean PublicationService publications;
    @Test void feedIsPublicAndFiltersAreOptional() throws Exception {
        when(publications.searchTrips(null, null, null, "passenger", 0, 20)).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));
        mvc.perform(get("/api/trips"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray())
            .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.totalElements").value(0));
        verify(publications).searchTrips(null, null, null, "passenger", 0, 20);
    }
    @Test void personalListRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/my/trips")).andExpect(status().isUnauthorized());
        verifyNoInteractions(publications);
    }
    @Test void creationRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/trips").with(csrf()).contentType("application/json").content("{}"))
            .andExpect(status().isUnauthorized());
        verifyNoInteractions(publications);
    }
    @Test
    @org.springframework.security.test.context.support.WithMockUser
    void parcelOnlyPublicationDoesNotRequireVehicleIdOrPassengerPrice() throws Exception {
        String departure = java.time.OffsetDateTime.now(java.time.ZoneOffset.ofHours(6)).plusDays(1).toString();
        String location = "{\"label\":\"Бишкек\",\"latitude\":42.87,\"longitude\":74.59,\"localityKey\":\"kg:bishkek\",\"localityName\":\"Бишкек\"}";
        String body = "{\"from\":" + location + ",\"to\":" + location + ",\"departureAt\":\"" + departure
                + "\",\"offeredSeats\":0,\"allowsParcels\":true,\"allowsBaggage\":false,\"pricePerPassenger\":null}";
        mvc.perform(post("/api/trips").with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isCreated());
        verify(publications).createTrip(org.mockito.ArgumentMatchers.argThat(request ->
                request.vehicleId() == null && request.offeredSeats() == 0 && request.pricePerPassenger() == null
                        && request.allowsParcels() && !request.allowsBaggage()));
    }
}
