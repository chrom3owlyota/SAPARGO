package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.dto.LocationResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.RideRequestResponse;
import kg.attractor.sapargo.dto.UserSummaryResponse;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.models.enums.RideRequestStatus;
import kg.attractor.sapargo.models.enums.RideSort;
import kg.attractor.sapargo.service.RideRequestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(RideRequestController.class)
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class RideRequestControllerTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @MockitoBean RideRequestService rideRequests;

    @Test
    void searchPassesTheSortToTheServiceAndRejectsUnknownOrders() throws Exception {
        UUID id = UUID.randomUUID();
        when(rideRequests.search("kg:bishkek", "kg:naryn", null, 2, new BigDecimal("900"), "CAR",
                RideSort.PASSENGERS_DESC, 1, 9))
                .thenReturn(new PageResponse<>(List.of(response(id)), 1, 9, 10));

        mvc.perform(get("/api/ride-requests").param("fromLocalityKey", "kg:bishkek")
                        .param("toLocalityKey", "kg:naryn").param("minSeats", "2").param("maxPrice", "900")
                        .param("vehicleType", "CAR").param("sort", "PASSENGERS_DESC")
                        .param("page", "1").param("size", "9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id.toString()));
        mvc.perform(get("/api/ride-requests").param("sort", "PRICE_ASC"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
    }

    @Test
    void searchAndDetailsArePublic() throws Exception {
        UUID id = UUID.randomUUID();
        when(rideRequests.search("kg:bishkek", "kg:naryn", LocalDate.of(2026, 10, 20), 0, 20))
                .thenReturn(new PageResponse<>(List.of(response(id)), 0, 20, 1));
        when(rideRequests.findById(id)).thenReturn(response(id));

        mvc.perform(get("/api/ride-requests").param("fromLocalityKey", "kg:bishkek")
                        .param("toLocalityKey", "kg:naryn").param("date", "2026-10-20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.items[0].desiredPrice").value("700.00"))
                .andExpect(jsonPath("$.items[0].contactMethod").value("WHATSAPP"))
                .andExpect(jsonPath("$.items[0].passenger.phone").doesNotExist())
                .andExpect(jsonPath("$.items[0].passenger.email").doesNotExist())
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/ride-requests/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void writesAndPersonalListRequireAuthentication() throws Exception {
        mvc.perform(post("/api/ride-requests").with(csrf()).contentType("application/json")
                        .content(mapper.writeValueAsString(validBody())))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/ride-requests/{id}/cancel", UUID.randomUUID()).with(csrf()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/my/ride-requests")).andExpect(status().isUnauthorized());
        verifyNoInteractions(rideRequests);
    }

    @Test
    @WithMockUser
    void creationWithoutCsrfIsRejected() throws Exception {
        mvc.perform(post("/api/ride-requests").contentType("application/json")
                        .content(mapper.writeValueAsString(validBody())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("csrf_invalid"));
        verifyNoInteractions(rideRequests);
    }

    @Test
    @WithMockUser
    void missingRequiredFieldsAreReportedPerField() throws Exception {
        mvc.perform(post("/api/ride-requests").with(csrf()).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fieldErrors.from").value("required"))
                .andExpect(jsonPath("$.fieldErrors.to").value("required"))
                .andExpect(jsonPath("$.fieldErrors.departureAt").value("required"))
                .andExpect(jsonPath("$.fieldErrors.passengers").value("required"))
                .andExpect(jsonPath("$.fieldErrors.baggage").value("required"))
                .andExpect(jsonPath("$.fieldErrors.contactMethod").value("required"));
        verifyNoInteractions(rideRequests);
    }

    @Test
    @WithMockUser
    void fieldRulesMatchTheContract() throws Exception {
        expectFieldError("passengers", 0, "passengers", "out_of_range");
        expectFieldError("passengers", 9, "passengers", "out_of_range");
        expectFieldError("desiredPrice", "-1", "desiredPrice", "out_of_range");
        expectFieldError("desiredPrice", "700.555", "desiredPrice", "invalid_precision");
        expectFieldError("comment", "x".repeat(1001), "comment", "invalid_length");
        expectFieldError("departureAt", OffsetDateTime.now(ZoneOffset.ofHours(6)).minusHours(1).toString(),
                "departureAt", "must_be_future");
        Map<String, Object> missingKey = validBody();
        @SuppressWarnings("unchecked")
        Map<String, Object> from = (Map<String, Object>) missingKey.get("from");
        from.put("localityKey", "");
        mvc.perform(post("/api/ride-requests").with(csrf()).contentType("application/json")
                        .content(mapper.writeValueAsString(missingKey)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['from.localityKey']").value("required"));
        verifyNoInteractions(rideRequests);
    }

    @Test
    @WithMockUser
    void unknownContactMethodIsInvalidRequest() throws Exception {
        Map<String, Object> body = validBody();
        body.put("contactMethod", "SMS");
        mvc.perform(post("/api/ride-requests").with(csrf()).contentType("application/json")
                        .content(mapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_request"));
        verifyNoInteractions(rideRequests);
    }

    @Test
    @WithMockUser
    void validRequestIsCreated() throws Exception {
        UUID id = UUID.randomUUID();
        when(rideRequests.create(any())).thenReturn(response(id));
        mvc.perform(post("/api/ride-requests").with(csrf()).contentType("application/json")
                        .content(mapper.writeValueAsString(validBody())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()));
        verify(rideRequests).create(any());
    }

    private void expectFieldError(String field, Object value, String errorField, String code) throws Exception {
        Map<String, Object> body = validBody();
        body.put(field, value);
        mvc.perform(post("/api/ride-requests").with(csrf()).contentType("application/json")
                        .content(mapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fieldErrors." + errorField).value(code));
    }

    private static Map<String, Object> validBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", location("Бишкек", "kg:bishkek"));
        body.put("to", location("Нарын", "kg:naryn"));
        body.put("departureAt", OffsetDateTime.now(ZoneOffset.ofHours(6)).plusDays(1).withNano(0).toString());
        body.put("passengers", 2);
        body.put("baggage", true);
        body.put("desiredPrice", "700.00");
        body.put("comment", "Выезд утром");
        body.put("contactMethod", "WHATSAPP");
        return body;
    }

    private static Map<String, Object> location(String label, String key) {
        Map<String, Object> location = new LinkedHashMap<>();
        location.put("label", label);
        location.put("latitude", 42.87);
        location.put("longitude", 74.59);
        location.put("localityKey", key);
        location.put("localityName", label);
        return location;
    }

    private static RideRequestResponse response(UUID id) {
        LocationResponse from = new LocationResponse("Бишкек", new BigDecimal("42.87"), new BigDecimal("74.59"), "kg:bishkek", "Бишкек");
        LocationResponse to = new LocationResponse("Нарын", new BigDecimal("41.42"), new BigDecimal("75.99"), "kg:naryn", "Нарын");
        OffsetDateTime time = OffsetDateTime.of(2026, 10, 20, 11, 0, 0, 0, ZoneOffset.ofHours(6));
        return new RideRequestResponse(id, "SGO00000001", new UserSummaryResponse(UUID.randomUUID(), "Пассажир"), from, to, time,
                2, true, new BigDecimal("700.00"), null, ContactMethod.WHATSAPP, RideRequestStatus.OPEN, true, time, time);
    }
}
