package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.config.SecurityConfig;
import kg.attractor.sapargo.config.SecurityErrorWriter;
import kg.attractor.sapargo.dto.CargoRequestCreateRequest;
import kg.attractor.sapargo.dto.TripCreateRequest;
import kg.attractor.sapargo.dto.ParcelOrderCreateRequest;
import kg.attractor.sapargo.dto.ParcelOrderResponse;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;
import kg.attractor.sapargo.service.ParcelOrderService;
import kg.attractor.sapargo.exception.ApiExceptionHandler;
import kg.attractor.sapargo.service.CargoRequestService;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@WebMvcTest({TripController.class, CargoRequestController.class, ParcelOrderController.class})
@Import({SecurityConfig.class, SecurityErrorWriter.class, ApiExceptionHandler.class})
@WithMockUser
class PublicationTimeJsonTest {
    @Autowired MockMvc mvc;
    @MockitoBean PublicationService publications;
    @MockitoBean CargoRequestService cargoRequests;
    @MockitoBean ParcelOrderService parcels;

    private static final ZoneOffset BISHKEK = ZoneOffset.ofHours(6);
    private static final String LOCATION = """
            {"label":"Бишкек","latitude":42.87,"longitude":74.59,
             "localityKey":"kg:bishkek","localityName":"Бишкек"}
            """;

    @Test
    void tripDepartureKeepsTheSubmittedOffsetAndLocalDate() throws Exception {
        OffsetDateTime departure = future();
        String body = """
                {"from":%s,"to":%s,"departureAt":"%s","offeredSeats":3,
                 "allowsParcels":false,"allowsBaggage":true,"pricePerPassenger":"700"}
                """.formatted(LOCATION, LOCATION, departure);
        mvc.perform(post("/api/trips").with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isCreated());
        ArgumentCaptor<TripCreateRequest> request = ArgumentCaptor.forClass(TripCreateRequest.class);
        verify(publications).createTrip(request.capture());
        assertEquals(departure, request.getValue().departureAt());
        assertEquals(BISHKEK, request.getValue().departureAt().getOffset());
        assertEquals(false, request.getValue().allowsAnimals());
    }

    @Test
    void tripCreationAcceptsAnimalTransportSetting() throws Exception {
        OffsetDateTime departure = future();
        String body = """
                {"from":%s,"to":%s,"departureAt":"%s","offeredSeats":3,
                 "allowsParcels":false,"allowsBaggage":true,"allowsAnimals":true,
                 "pricePerPassenger":"700"}
                """.formatted(LOCATION, LOCATION, departure);
        mvc.perform(post("/api/trips").with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isCreated());
        ArgumentCaptor<TripCreateRequest> request = ArgumentCaptor.forClass(TripCreateRequest.class);
        verify(publications).createTrip(request.capture());
        assertEquals(true, request.getValue().allowsAnimals());
    }

    @Test
    void cargoDepartureKeepsTheSubmittedOffsetAndLocalDate() throws Exception {
        OffsetDateTime departure = future();
        String body = """
                {"from":%s,"to":%s,"departureAt":"%s","cargoType":"Мебель",
                 "vehicleType":"PORTER","weightKg":"150","dimensions":"200 × 90 × 80 см","budget":"2000"}
                """.formatted(LOCATION, LOCATION, departure);
        mvc.perform(post("/api/cargo-requests").with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isCreated());
        ArgumentCaptor<CargoRequestCreateRequest> request = ArgumentCaptor.forClass(CargoRequestCreateRequest.class);
        verify(publications).createCargo(request.capture());
        assertEquals(departure, request.getValue().departureAt());
        assertEquals(BISHKEK, request.getValue().departureAt().getOffset());
    }

    @Test
    void parcelTimeUsesHourAndMinuteJsonFormat() throws Exception {
        LocalDate date = future().toLocalDate();
        var result = new ParcelOrderResponse(UUID.randomUUID(), "SGO12345678", null, null, null,
                "DOCUMENTS", "Documents", BigDecimal.ONE, null, date, BigDecimal.TEN,
                ParcelOrderStatus.OPEN, true, null, null, null, null, LocalTime.of(12, 30));
        when(parcels.create(any())).thenReturn(result);
        String body = """
                {"from":%s,"to":%s,"date":"%s","time":"12:30","category":"DOCUMENTS",
                 "description":"Documents","weightKg":"1","budget":"10"}
                """.formatted(LOCATION, LOCATION, date);
        mvc.perform(post("/api/parcel-orders").with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.time").value("12:30"));
        ArgumentCaptor<ParcelOrderCreateRequest> input = ArgumentCaptor.forClass(ParcelOrderCreateRequest.class);
        verify(parcels).create(input.capture());
        assertEquals(LocalTime.of(12, 30), input.getValue().time());
        assertEquals(date, input.getValue().date());
    }

    @Test
    void parcelDateWithoutTimeRemainsSupported() throws Exception {
        String body = """
                {"from":%s,"to":%s,"date":"%s","category":"DOCUMENTS",
                 "description":"Documents","weightKg":"1","budget":"10"}
                """.formatted(LOCATION, LOCATION, future().toLocalDate());
        mvc.perform(post("/api/parcel-orders").with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isCreated());
        ArgumentCaptor<ParcelOrderCreateRequest> input = ArgumentCaptor.forClass(ParcelOrderCreateRequest.class);
        verify(parcels).create(input.capture());
        assertEquals(null, input.getValue().time());
    }

    private static OffsetDateTime future() {
        return LocalDate.now(BISHKEK).plusDays(3).atTime(1, 30).atOffset(BISHKEK);
    }
}
