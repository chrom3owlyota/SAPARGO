package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.dto.CargoRequestResponse;
import kg.attractor.sapargo.dto.LocationResponse;
import kg.attractor.sapargo.dto.ParcelOrderResponse;
import kg.attractor.sapargo.dto.RideRequestResponse;
import kg.attractor.sapargo.dto.TripMatchesResponse;
import kg.attractor.sapargo.dto.UserSummaryResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.models.enums.ParcelCategory;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.service.TripMatchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TripMatchController.class)
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class TripMatchControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean TripMatchService matches;

    @Test
    void matchesRequireAuthentication() throws Exception {
        mvc.perform(get("/api/trips/{id}/matches", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(matches);
    }

    @Test
    @WithMockUser
    void driverReceivesAllMatchListsWithoutContacts() throws Exception {
        UUID tripId = UUID.randomUUID();
        when(matches.findMatches(tripId)).thenReturn(response(tripId));

        mvc.perform(get("/api/trips/{id}/matches", tripId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tripId").value(tripId.toString()))
                .andExpect(jsonPath("$.dateFrom").value("2026-10-26"))
                .andExpect(jsonPath("$.dateTo").value("2026-10-28"))
                .andExpect(jsonPath("$.availableSeats").value(3))
                .andExpect(jsonPath("$.rideRequests[0].passengers").value(2))
                .andExpect(jsonPath("$.rideRequests[0].desiredPrice").value("700.00"))
                .andExpect(jsonPath("$.rideRequests[0].passenger.phone").doesNotExist())
                .andExpect(jsonPath("$.parcelOrders[0].budget").value("300.00"))
                .andExpect(jsonPath("$.parcelOrders[0].date").value("2026-10-27"))
                .andExpect(jsonPath("$.cargoRequests[0].vehicleType").value("PORTER"))
                .andExpect(jsonPath("$.cargoRequests[0].client.phone").doesNotExist());
    }

    @Test
    @WithMockUser
    void serviceErrorsKeepTheirCodes() throws Exception {
        UUID foreign = UUID.randomUUID();
        UUID closed = UUID.randomUUID();
        UUID missing = UUID.randomUUID();
        when(matches.findMatches(foreign)).thenThrow(new ApiException(HttpStatus.FORBIDDEN, "forbidden"));
        when(matches.findMatches(closed)).thenThrow(new ApiException(HttpStatus.CONFLICT, "publication_closed"));
        when(matches.findMatches(missing)).thenThrow(new ApiException(HttpStatus.NOT_FOUND, "not_found"));

        mvc.perform(get("/api/trips/{id}/matches", foreign))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
        mvc.perform(get("/api/trips/{id}/matches", closed))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("publication_closed"));
        mvc.perform(get("/api/trips/{id}/matches", missing))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("not_found"));
    }

    @Test
    @WithMockUser
    void invalidTripIdIsInvalidRequest() throws Exception {
        mvc.perform(get("/api/trips/{id}/matches", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        verifyNoInteractions(matches);
    }

    private static TripMatchesResponse response(UUID tripId) {
        LocationResponse from = new LocationResponse("Бишкек", new BigDecimal("42.87"), new BigDecimal("74.59"), "kg:bishkek", "Бишкек");
        LocationResponse to = new LocationResponse("Нарын", new BigDecimal("41.42"), new BigDecimal("75.99"), "kg:naryn", "Нарын");
        OffsetDateTime time = OffsetDateTime.of(2026, 10, 27, 11, 0, 0, 0, ZoneOffset.ofHours(6));
        UserSummaryResponse author = new UserSummaryResponse(UUID.randomUUID(), "Клиент");
        RideRequestResponse ride = new RideRequestResponse(UUID.randomUUID(), author, from, to, time, 2, true,
                new BigDecimal("700.00"), null, ContactMethod.WHATSAPP, RideRequestStatus.OPEN, true, time, time);
        ParcelOrderResponse parcel = new ParcelOrderResponse(UUID.randomUUID(), author, from, to, ParcelCategory.BOX,
                "Коробка", new BigDecimal("2.000"), null, LocalDate.of(2026, 10, 27), new BigDecimal("300.00"),
                ParcelOrderStatus.OPEN, true, time, time);
        CargoRequestResponse cargo = new CargoRequestResponse(UUID.randomUUID(), author, from, to, time,
                VehicleType.PORTER, "Мебель", new BigDecimal("150.000"), "Диван", new BigDecimal("2000.00"),
                null, 0, CargoRequestStatus.OPEN, true, time, time);
        return new TripMatchesResponse(tripId, LocalDate.of(2026, 10, 26), LocalDate.of(2026, 10, 28), 3,
                List.of(ride), List.of(parcel), List.of(cargo));
    }
}
