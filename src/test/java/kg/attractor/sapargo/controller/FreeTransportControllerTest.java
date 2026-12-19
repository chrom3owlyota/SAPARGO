package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.service.FreeTransportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(FreeTransportController.class)
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class FreeTransportControllerTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean FreeTransportService transports;

    @Test
    void guestsCanSearchAndReadWithoutPrivateVehicleOrUserData() throws Exception {
        var result = response();
        when(transports.search(null, null, null, null, null, null, 0, 20))
                .thenReturn(new PageResponse<>(List.of(result), 0, 20, 1));
        when(transports.findById(result.id())).thenReturn(result);
        mvc.perform(get("/api/free-transports"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].driver.phone").doesNotExist())
                .andExpect(jsonPath("$.items[0].vehicle.licensePlate").doesNotExist());
        mvc.perform(get("/api/free-transports/" + result.id()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.price").value("100.00"))
                .andExpect(jsonPath("$.driver.email").doesNotExist())
                .andExpect(jsonPath("$.driver.phone").doesNotExist())
                .andExpect(jsonPath("$.driver.password").doesNotExist())
                .andExpect(jsonPath("$.vehicle.licensePlate").doesNotExist())
                .andExpect(jsonPath("$.availableFrom").value("2030-01-03T01:30:00+06:00"));
    }

    @Test
    void privateOperationsRequireLoginAndWritesRequireCsrf() throws Exception {
        String id = UUID.randomUUID().toString();
        mvc.perform(get("/api/my/free-transports")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/free-transports").with(csrf()).contentType("application/json").content(validJson()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/free-transports/" + id + "/withdraw").with(csrf()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/free-transports").with(user("driver"))
                        .contentType("application/json").content(validJson()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("csrf_invalid"));
        mvc.perform(post("/api/free-transports/" + id + "/withdraw").with(user("driver")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("csrf_invalid"));
        verifyNoInteractions(transports);
    }

    @Test
    void createPreservesOffsetsInsteadOfConvertingInputToUtc() throws Exception {
        when(transports.create(any())).thenReturn(response());
        mvc.perform(post("/api/free-transports").with(user("driver")).with(csrf())
                        .contentType("application/json").content(validJson()))
                .andExpect(status().isCreated());
        var captured = ArgumentCaptor.forClass(FreeTransportCreateRequest.class);
        verify(transports).create(captured.capture());
        assertEquals(ZoneOffset.ofHours(6), captured.getValue().availableFrom().getOffset());
        assertEquals(ZoneOffset.ofHours(6), captured.getValue().availableUntil().getOffset());
        assertEquals(1, captured.getValue().availableFrom().getHour());
        assertEquals(new BigDecimal("100.00"), captured.getValue().price());
    }

    @ParameterizedTest
    @ValueSource(strings = {"mode", "availableFrom", "availableUntil", "priceUnit"})
    void missingRequiredFieldsAreReportedAtFields(String field) throws Exception {
        var input = (ObjectNode) json.readTree(validJson());
        input.remove(field);
        mvc.perform(post("/api/free-transports").with(user("driver")).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(input)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['" + field + "']").value("required"));
        verifyNoInteractions(transports);
    }

    @Test
    void validatesNestedLocationsAndConditions() throws Exception {
        var input = (ObjectNode) json.readTree(validJson());
        ((ObjectNode) input.get("area")).put("latitude", new BigDecimal("90.1"));
        ((ObjectNode) input.get("area")).put("localityKey", " ");
        input.put("conditions", "x".repeat(1001));
        mvc.perform(post("/api/free-transports").with(user("driver")).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(input)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['area.latitude']").value("out_of_range"))
                .andExpect(jsonPath("$.fieldErrors['area.localityKey']").value("required"))
                .andExpect(jsonPath("$.fieldErrors.conditions").value("invalid_length"));
        verifyNoInteractions(transports);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-number", "0", "0,5", "1500.50", "300001"})
    void invalidPriceIsReportedAtPriceField(String price) throws Exception {
        mvc.perform(post("/api/free-transports").with(user("driver")).with(csrf())
                        .contentType("application/json").content(validJson().replace("100.00", price)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fieldErrors.price").exists());
        verifyNoInteractions(transports);
    }

    @ParameterizedTest
    @CsvSource({"mode,UNKNOWN", "priceUnit,UNKNOWN", "availableFrom,not-a-date"})
    void malformedJsonValuesUseStandardError(String field, String value) throws Exception {
        var input = (ObjectNode) json.readTree(validJson());
        input.put(field, value);
        mvc.perform(post("/api/free-transports").with(user("driver")).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(input)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("invalid_request"));
        verifyNoInteractions(transports);
    }

    @Test
    void invalidQueryValuesAndScopeDoNotReachService() throws Exception {
        for (String query : List.of("mode=OTHER", "vehicleType=other", "date=bad", "page=abc")) {
            mvc.perform(get("/api/free-transports?" + query)).andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/free-transports/not-a-uuid")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/my/free-transports?scope=other").with(user("driver")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("invalid_request"));
        verifyNoInteractions(transports);
    }

    private static String validJson() {
        return """
                {"mode":"AREA","area":{"label":"Бишкек","latitude":42.87,"longitude":74.59,
                 "localityKey":"kg:bishkek","localityName":"Бишкек"},
                 "availableFrom":"2030-01-03T01:30:00+06:00","availableUntil":"2030-01-04T00:00:00+06:00",
                 "conditions":"Мебель","priceUnit":"PER_HOUR","price":"100.00"}
                """;
    }

    private static FreeTransportResponse response() {
        var start = OffsetDateTime.parse("2030-01-03T01:30:00+06:00");
        var point = new LocationResponse("Бишкек", new BigDecimal("42.87"), new BigDecimal("74.59"), "kg:bishkek", "Бишкек");
        var vehicle = new PublicVehicleResponse(UUID.randomUUID(), "PORTER", "Hyundai", "Porter", "White", 2,
                new BigDecimal("1000.000"), BodyType.CLOSED);
        return new FreeTransportResponse(UUID.randomUUID(), "SGO00000001", new UserSummaryResponse(UUID.randomUUID(), "Driver"), vehicle,
                FreeTransportMode.AREA, null, null, point, start, start.plusHours(5), "Мебель",
                FreeTransportPriceUnit.PER_HOUR, new BigDecimal("100.00"), FreeTransportStatus.OPEN, true, start, start);
    }
}
