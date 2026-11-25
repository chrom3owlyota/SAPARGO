package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.service.*;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SearchFiltersControllerTest {
    @Mock PublicationService publications;
    @Mock CargoRequestService cargo;
    @Mock RideRequestService rides;
    @Mock ParcelOrderService parcels;
    @Mock FreeTransportService transports;
    private final LocalDate date = LocalDate.of(2030, 5, 15);
    private final BigDecimal limit = new BigDecimal("500.25");

    @Test void passengerRequestsCombineSeatsPriceVehicleAndPagination() {
        var page = new PageResponse<RideRequestResponse>(List.of(), 2, 10, 31);
        when(rides.search("from", "to", date, 3, limit, VehicleType.MINIVAN, 2, 10)).thenReturn(page);
        assertSame(page, new RideRequestController(rides).search("from", "to", date,
                "3", "500.25", VehicleType.MINIVAN, 2, 10));
    }

    @Test void parcelRequestsCombinePriceVehicleAndPagination() {
        var page = new PageResponse<ParcelOrderResponse>(List.of(), 2, 10, 31);
        when(parcels.search("from", "to", date, VehicleType.CAR, limit, 2, 10)).thenReturn(page);
        assertSame(page, new ParcelOrderController(parcels).search("from", "to", date,
                "500.25", VehicleType.CAR, 2, 10));
    }

    @Test void freeTransportCombinesCapacityPriceRouteAndPagination() {
        var page = new PageResponse<FreeTransportResponse>(List.of(), 2, 10, 31);
        when(transports.search(FreeTransportMode.ROUTE, "from", "to", null, date,
                VehicleType.MINIVAN, 3, limit, 2, 10)).thenReturn(page);
        assertSame(page, new FreeTransportController(transports).search(FreeTransportMode.ROUTE,
                "from", "to", null, date, VehicleType.MINIVAN, "3", "500.25", 2, 10));
    }

    @Test void cargoAndAnimalPricesKeepTheirExistingSortAndPaging() {
        var page = new PageResponse<CargoRequestResponse>(List.of(), 2, 10, 31);
        when(publications.searchCargo("from", "to", date, VehicleType.PORTER,
                CargoSort.PRICE_DESC, limit, 2, 10)).thenReturn(page);
        assertSame(page, new CargoRequestController(publications).search("from", "to", date,
                VehicleType.PORTER, CargoSort.PRICE_DESC, "500.25", 2, 10));
        when(publications.searchAnimals("from", "to", date, VehicleType.TRUCK,
                CargoSort.PUBLISHED, limit, 2, 10)).thenReturn(page);
        assertSame(page, new AnimalRequestController(publications, cargo).search("from", "to", date,
                VehicleType.TRUCK, CargoSort.PUBLISHED, "500.25", 2, 10));
    }

    @Test void invalidNumericFiltersNeverReachTheServices() {
        for (String value : List.of("-1", "1.1", "0", "NaN", "2147483648", "")) {
            assertThrows(ApiException.class, () -> new RideRequestController(rides)
                    .search(null, null, null, value, null, null, 0, 20));
            assertThrows(ApiException.class, () -> new FreeTransportController(transports)
                    .search(null, null, null, null, null, null, value, null, 0, 20));
        }
        for (String value : List.of("-1", "NaN", "1e3", "10,5", "1.001", "10000000000", "")) {
            assertThrows(ApiException.class, () -> new ParcelOrderController(parcels)
                    .search(null, null, null, value, null, 0, 20));
            assertThrows(ApiException.class, () -> new AnimalRequestController(publications, cargo)
                    .search(null, null, null, null, null, value, 0, 20));
        }
        verifyNoInteractions(rides, parcels, transports, publications);
    }

    @Test void aZeroPriceLimitIsAllowed() {
        assertEquals(BigDecimal.ZERO, SearchFilterValues.maxPrice("0"));
        assertNull(SearchFilterValues.maxPrice(null));
        assertNull(SearchFilterValues.minSeats(null));
    }
}
