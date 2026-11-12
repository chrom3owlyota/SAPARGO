package kg.attractor.sapargo;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.controller.CargoOfferController;
import kg.attractor.sapargo.controller.ParcelRequestController;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ParcelRequestResponse;
import kg.attractor.sapargo.dto.UserSummaryResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.models.enums.ParcelRequestStatus;
import kg.attractor.sapargo.service.CargoOfferService;
import kg.attractor.sapargo.service.ParcelRequestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {ParcelRequestController.class, CargoOfferController.class})
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
class OfferControllerTests {
    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ParcelRequestService parcelRequestService;

    @MockitoBean
    private CargoOfferService cargoOfferService;

    @Test
    void parcelRequestRequiresLogin() throws Exception {
        mvc.perform(post("/api/trips/{id}/parcel-requests", UUID.randomUUID()).with(csrf())
                        .contentType("application/json").content("{\"description\":\"Коробка 3 кг\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("authentication_required"));
    }

    @Test
    @WithMockUser
    void blankParcelDescriptionIsRejected() throws Exception {
        mvc.perform(post("/api/trips/{id}/parcel-requests", UUID.randomUUID()).with(csrf())
                        .contentType("application/json").content("{\"description\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.fieldErrors.description").value("required"));
    }

    @Test
    @WithMockUser
    void priceWithThreeDecimalsIsRejected() throws Exception {
        mvc.perform(post("/api/parcel-requests/{id}/quote", UUID.randomUUID()).with(csrf())
                        .contentType("application/json").content("{\"price\":12.345}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.price").value("invalid_precision"));
    }

    @Test
    @WithMockUser
    void priceCanBeSentAsString() throws Exception {
        when(parcelRequestService.quote(any(), any())).thenReturn(parcel("300.00", ParcelRequestStatus.PRICE_OFFERED));

        mvc.perform(post("/api/parcel-requests/{id}/quote", UUID.randomUUID()).with(csrf())
                        .contentType("application/json").content("{\"price\":\"300.00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PRICE_OFFERED"));
    }

    @Test
    @WithMockUser
    void moneyIsReturnedAsString() throws Exception {
        when(parcelRequestService.findMine(null, 0, 20)).thenReturn(new PageResponse<>(
                List.of(parcel("300.00", ParcelRequestStatus.CONFIRMED)), 0, 20, 1));

        mvc.perform(get("/api/my/parcel-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].price").value("300.00"))
                .andExpect(jsonPath("$.items[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @WithMockUser
    void secondDriverSelectionReturnsConflict() throws Exception {
        when(cargoOfferService.accept(any()))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "driver_already_selected"));

        mvc.perform(post("/api/cargo-offers/{id}/accept", UUID.randomUUID()).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("driver_already_selected"));
    }

    private static ParcelRequestResponse parcel(String price, ParcelRequestStatus status) {
        OffsetDateTime now = OffsetDateTime.parse("2026-10-08T12:00:00+06:00");
        return new ParcelRequestResponse(UUID.randomUUID(), "SGO00000001", UUID.randomUUID(),
                new UserSummaryResponse(UUID.randomUUID(), "Клиент"),
                "Коробка с одеждой, 3 кг", new BigDecimal(price), status, now, now, false, null);
    }
}