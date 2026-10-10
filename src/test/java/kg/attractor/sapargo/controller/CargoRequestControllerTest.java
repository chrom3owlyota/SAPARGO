package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.CargoRequestSearchRequest;
import kg.attractor.sapargo.models.CargoRequest;
import kg.attractor.sapargo.models.Location;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.service.CargoRequestService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CargoRequestControllerTest {

    @Mock
    private CargoRequestService cargoRequestService;

    @Test
    void searchShouldReturnCargoRequestData() {
        CargoRequestController controller =
                new CargoRequestController(cargoRequestService);

        CargoRequest cargoRequest = new CargoRequest();
        cargoRequest.setId(UUID.randomUUID());
        cargoRequest.setFrom(createLocation("Бишкек", "bishkek"));
        cargoRequest.setTo(createLocation("Нарын", "naryn"));
        cargoRequest.setDepartureAt(OffsetDateTime.now().plusDays(3));
        cargoRequest.setCargoType("Строительные материалы");
        cargoRequest.setVehicleType(VehicleType.PORTER);
        cargoRequest.setWeightKg(new BigDecimal("500"));
        cargoRequest.setBudget(new BigDecimal("5000"));
        cargoRequest.setStatus(CargoRequestStatus.OPEN);

        LocalDate date = LocalDate.now().plusDays(3);

        when(cargoRequestService.search(any(CargoRequestSearchRequest.class)))
                .thenReturn(List.of(cargoRequest));

        List<CargoRequestController.CargoRequestSearchResponse> result =
                controller.search(
                        "bishkek",
                        "naryn",
                        date,
                        VehicleType.PORTER
                );

        assertEquals(1, result.size());
        assertEquals("Бишкек", result.get(0).from());
        assertEquals("Нарын", result.get(0).to());
        assertEquals(VehicleType.PORTER, result.get(0).vehicleType());
        assertEquals(new BigDecimal("500"), result.get(0).weightKg());
        assertEquals(new BigDecimal("5000"), result.get(0).budget());

        verify(cargoRequestService).search(
                new CargoRequestSearchRequest(
                        "bishkek",
                        "naryn",
                        date,
                        VehicleType.PORTER
                )
        );
    }

    private Location createLocation(String label, String key) {
        Location location = new Location();
        location.setLabel(label);
        location.setLocalityKey(key);
        location.setLocalityName(label);
        location.setLatitude(new BigDecimal("42.87"));
        location.setLongitude(new BigDecimal("74.59"));
        return location;
    }
}
