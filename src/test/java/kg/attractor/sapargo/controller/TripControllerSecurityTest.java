package kg.attractor.sapargo.controller;
import kg.attractor.sapargo.config.*;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.models.enums.VehicleType;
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
        when(publications.searchTrips(null, null, null, "passenger", null, null, null, null, 0, 20))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0));
        mvc.perform(get("/api/trips"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.totalElements").value(0));
        verify(publications).searchTrips(null, null, null, "passenger", null, null, null, null, 0, 20);
    }

    @Test void validSearchFiltersArePassedToTheService() throws Exception {
        when(publications.searchTrips(null, null, null, "passenger", 4,
                new java.math.BigDecimal("600.00"), VehicleType.MINIVAN, null, 0, 20))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0));

        mvc.perform(get("/api/trips")
                        .param("minSeats", "4")
                        .param("maxPrice", "600.00")
                        .param("vehicleType", "MINIVAN"))
                .andExpect(status().isOk());

        verify(publications).searchTrips(null, null, null, "passenger", 4,
                new java.math.BigDecimal("600.00"), VehicleType.MINIVAN, null, 0, 20);
    }

    @Test void animalTransportFilterIsPassedToTheService() throws Exception {
        when(publications.searchTrips(null, null, null, "passenger", null, null, null, true, 0, 20))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0));

        mvc.perform(get("/api/trips").param("allowsAnimals", "true"))
                .andExpect(status().isOk());

        verify(publications).searchTrips(null, null, null, "passenger", null, null, null, true, 0, 20);
    }

    @Test void invalidAnimalTransportFilterReturnsInvalidRequest() throws Exception {
        mvc.perform(get("/api/trips").param("allowsAnimals", "sometimes"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        verifyNoInteractions(publications);
    }

    @Test void invalidMinSeatsReturnsInvalidRequest() throws Exception {
        mvc.perform(get("/api/trips").param("minSeats", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        verifyNoInteractions(publications);
    }

    @Test void minSeatsMustBePositiveInteger() throws Exception {
        mvc.perform(get("/api/trips").param("minSeats", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        verifyNoInteractions(publications);
    }

    @Test void maxPriceRejectsNegativeAndMoreThanTwoDecimals() throws Exception {
        mvc.perform(get("/api/trips").param("maxPrice", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        mvc.perform(get("/api/trips").param("maxPrice", "1.234"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        verifyNoInteractions(publications);
    }

    @Test void invalidVehicleTypeReturnsInvalidRequest() throws Exception {
        mvc.perform(get("/api/trips").param("vehicleType", "PLANE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        verifyNoInteractions(publications);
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
    void bothSeatEndpointsRejectFractionalCounts() throws Exception {
        String place = "{\"label\":\"Бишкек\",\"latitude\":42.87,\"longitude\":74.59,"
                + "\"localityKey\":\"kg:bishkek\",\"localityName\":\"Бишкек\"}";
        String body = "{\"from\":" + place + ",\"to\":" + place + ",\"departureAt\":\""
                + java.time.OffsetDateTime.now().plusDays(1) + "\",\"offeredSeats\":1.5,\"allowsParcels\":true,\"allowsBaggage\":false}";
        mvc.perform(post("/api/trips").with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.offeredSeats").value("invalid_precision"));
        mvc.perform(patch("/api/trips/{id}/seats", java.util.UUID.randomUUID()).with(csrf())
                        .contentType("application/json").content("{\"offeredSeats\":1.5}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.offeredSeats").value("invalid_precision"));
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
                request.vehicleId() == null && request.offeredSeats().signum() == 0 && request.pricePerPassenger() == null
                        && request.allowsParcels() && !request.allowsBaggage()
                        && !request.allowsAnimals()));
    }
}
