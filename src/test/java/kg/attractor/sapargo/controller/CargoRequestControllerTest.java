package kg.attractor.sapargo.controller;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.models.enums.CargoSort;
import kg.attractor.sapargo.service.CargoRequestService;
import kg.attractor.sapargo.service.impl.PublicationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;
@ExtendWith(MockitoExtension.class)
class CargoRequestControllerTest {
    @Mock PublicationService publications;
    @Test void passesCombinedFiltersAndPaginationToService() {
        LocalDate date = LocalDate.of(2030, 1, 2);
        PageResponse<CargoRequestResponse> page = new PageResponse<>(List.of(), 2, 10, 21);
        when(publications.searchCargo("kg:bishkek", "kg:naryn", date, "PORTER", CargoSort.PRICE_ASC, 2, 10))
                .thenReturn(page);
        assertSame(page, new CargoRequestController(publications, mock(CargoRequestService.class))
                .search("kg:bishkek", "kg:naryn", date, "PORTER", CargoSort.PRICE_ASC, null, null, 2, 10));
    }
}