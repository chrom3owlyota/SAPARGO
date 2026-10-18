package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.dto.LocationResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ParcelOrderResponse;
import kg.attractor.sapargo.dto.UserSummaryResponse;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.models.enums.ParcelCategory;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import kg.attractor.sapargo.service.ParcelOrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ParcelOrderController.class)
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class ParcelOrderControllerTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean ParcelOrderService orders;

    @Test
    void publicSearchAcceptsOptionalFilters() throws Exception {
        when(orders.search(null, null, null, 0, 20)).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));
        mvc.perform(get("/api/parcel-orders"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.totalElements").value(0));
        verify(orders).search(null, null, null, 0, 20);
    }

    @Test
    void publicDetailsContainNoContactOrAccountFields() throws Exception {
        var response = response();
        when(orders.findById(response.id())).thenReturn(response);
        mvc.perform(get("/api/parcel-orders/" + response.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sender.name").value("Sender"))
                .andExpect(jsonPath("$.sender.phone").doesNotExist())
                .andExpect(jsonPath("$.sender.email").doesNotExist())
                .andExpect(jsonPath("$.sender.password").doesNotExist())
                .andExpect(jsonPath("$.phone").doesNotExist())
                .andExpect(jsonPath("$.weightKg").value("3.000"))
                .andExpect(jsonPath("$.budget").value("300.00"))
                .andExpect(jsonPath("$.date").value("2030-01-03"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void privateOperationsRequireLoginAndWritesRequireCsrf() throws Exception {
        String id = UUID.randomUUID().toString();
        mvc.perform(get("/api/my/parcel-orders")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/parcel-orders").with(csrf()).contentType("application/json").content(validJson()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/parcel-orders/" + id + "/cancel").with(csrf()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/parcel-orders").with(user("sender@example.com"))
                        .contentType("application/json").content(validJson()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("csrf_invalid"));
        mvc.perform(post("/api/parcel-orders/" + id + "/cancel").with(user("sender@example.com")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("csrf_invalid"));
        verifyNoInteractions(orders);
    }

    @Test
    void validCreateReturns201AndUsesAuthenticatedService() throws Exception {
        when(orders.create(any())).thenReturn(response());
        mvc.perform(post("/api/parcel-orders").with(user("sender@example.com")).with(csrf())
                        .contentType("application/json").content(validJson()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("OPEN"));
        verify(orders).create(argThat(input -> input.category() == ParcelCategory.CLOTHES
                && input.date().equals(LocalDate.of(2030, 1, 3))));
    }

    @Test
    void reportsMissingCategoryZeroWeightAndMissingLocalityAtFields() throws Exception {
        String input = validJson().replace("\"category\":\"CLOTHES\"", "\"category\":null")
                .replace("\"weightKg\":\"3.000\"", "\"weightKg\":\"0\"")
                .replace("\"localityKey\":\"kg:bishkek\"", "\"localityKey\":\"\"");
        mvc.perform(post("/api/parcel-orders").with(user("sender@example.com")).with(csrf())
                        .contentType("application/json").content(input))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fieldErrors.category").value("required"))
                .andExpect(jsonPath("$.fieldErrors.weightKg").value("out_of_range"))
                .andExpect(jsonPath("$.fieldErrors['from.localityKey']").value("required"));
        verifyNoInteractions(orders);
    }

    @Test
    void rejectsExcessPrecisionAndNegativeBudget() throws Exception {
        String input = validJson().replace("\"weightKg\":\"3.000\"", "\"weightKg\":\"3.0001\"")
                .replace("\"budget\":\"300.00\"", "\"budget\":\"-1.001\"");
        mvc.perform(post("/api/parcel-orders").with(user("sender@example.com")).with(csrf())
                        .contentType("application/json").content(input))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.weightKg").value("invalid_precision"))
                .andExpect(jsonPath("$.fieldErrors.budget").exists());
        verifyNoInteractions(orders);
    }

    @Test
    void rejectsBlankDescriptionAndLongDimensions() throws Exception {
        String input = validJson().replace("\"description\":\"Одежда\"", "\"description\":\"  \"")
                .replace("\"dimensions\":null", "\"dimensions\":\"" + "x".repeat(201) + "\"");
        mvc.perform(post("/api/parcel-orders").with(user("sender@example.com")).with(csrf())
                        .contentType("application/json").content(input))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.description").value("required"))
                .andExpect(jsonPath("$.fieldErrors.dimensions").value("invalid_length"));
        verifyNoInteractions(orders);
    }

    @Test
    void rejectsMalformedDatesCategoriesAndIds() throws Exception {
        for (String input : List.of(validJson().replace("CLOTHES", "UNKNOWN"),
                validJson().replace("2030-01-03", "not-a-date"))) {
            mvc.perform(post("/api/parcel-orders").with(user("sender@example.com")).with(csrf())
                            .contentType("application/json").content(input))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("invalid_request"));
        }
        mvc.perform(get("/api/parcel-orders/not-a-uuid")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/parcel-orders?date=not-a-date")).andExpect(status().isBadRequest());
        verifyNoInteractions(orders);
    }

    @ParameterizedTest
    @ValueSource(strings = {"from", "to", "category", "description", "weightKg", "date", "budget"})
    void rejectsEveryMissingRequiredField(String field) throws Exception {
        var input = (ObjectNode) json.readTree(validJson());
        input.remove(field);
        mvc.perform(post("/api/parcel-orders").with(user("sender@example.com")).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(input)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fieldErrors['" + field + "']").value("required"));
        verifyNoInteractions(orders);
    }

    @ParameterizedTest
    @CsvSource({"from,latitude,90.0001", "from,longitude,-180.0001",
            "to,latitude,-90.0001", "to,longitude,180.0001"})
    void rejectsOutOfRangeCoordinates(String point, String coordinate, String value) throws Exception {
        var input = (ObjectNode) json.readTree(validJson());
        ((ObjectNode) input.get(point)).put(coordinate, new BigDecimal(value));
        mvc.perform(post("/api/parcel-orders").with(user("sender@example.com")).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(input)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['" + point + "." + coordinate + "']").value("out_of_range"));
        verifyNoInteractions(orders);
    }

    @ParameterizedTest
    @CsvSource({"weightKg,1000000000,invalid_precision", "weightKg,3.0001,invalid_precision",
            "weightKg,-1,out_of_range", "budget,10000000000,invalid_precision",
            "budget,0.001,invalid_precision", "budget,-0.01,out_of_range"})
    void rejectsInvalidNumericBounds(String field, String value, String code) throws Exception {
        var input = (ObjectNode) json.readTree(validJson());
        input.put(field, value);
        mvc.perform(post("/api/parcel-orders").with(user("sender@example.com")).with(csrf())
                        .contentType("application/json").content(json.writeValueAsString(input)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors['" + field + "']").value(code));
        verifyNoInteractions(orders);
    }

    @Test
    void rejectsDescriptionOverLimitAndMalformedBody() throws Exception {
        String input = validJson().replace("Одежда", "я".repeat(1001));
        mvc.perform(post("/api/parcel-orders").with(user("sender@example.com")).with(csrf())
                        .contentType("application/json").content(input))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.description").value("invalid_length"));
        mvc.perform(post("/api/parcel-orders").with(user("sender@example.com")).with(csrf())
                        .contentType("application/json").content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("invalid_request"));
        verifyNoInteractions(orders);
    }

    private static String validJson() {
        return """
                {"from":{"label":"Бишкек","latitude":42.8746,"longitude":74.5698,
                "localityKey":"kg:bishkek","localityName":"Бишкек"},
                "to":{"label":"Каракол","latitude":42.4907,"longitude":78.3936,
                "localityKey":"kg:karakol","localityName":"Каракол"},
                "category":"CLOTHES","description":"Одежда","weightKg":"3.000",
                "dimensions":null,"date":"2030-01-03","budget":"300.00"}
                """;
    }

    private static ParcelOrderResponse response() {
        var location = new LocationResponse("Бишкек", new BigDecimal("42.8746"),
                new BigDecimal("74.5698"), "kg:bishkek", "Бишкек");
        var now = OffsetDateTime.now(ZoneOffset.ofHours(6));
        return new ParcelOrderResponse(UUID.randomUUID(), new UserSummaryResponse(UUID.randomUUID(), "Sender"),
                location, location, ParcelCategory.CLOTHES, "Одежда", new BigDecimal("3.000"), null,
                LocalDate.of(2030, 1, 3), new BigDecimal("300.00"), ParcelOrderStatus.OPEN, true, now, now);
    }
}
