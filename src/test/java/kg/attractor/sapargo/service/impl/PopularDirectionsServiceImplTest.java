package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.PopularDirectionCount;
import kg.attractor.sapargo.dto.PopularDirectionResponse;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.TripRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PopularDirectionsServiceImplTest {
    @Mock private TripRepository trips;
    @Mock private CargoRequestRepository cargoRequests;

    @Test
    void combinesCountsByKeysSortsByCountAndLimitsToEightDirections() {
        List<PopularDirectionCount> tripRows = new ArrayList<>();
        tripRows.add(row("kg:bishkek", "Бишкек", "kg:naryn", "Нарын", 3));
        tripRows.add(row("kg:osh", "Ош", "kg:uzgen", "Өзгөн", 1));
        for (int index = 0; index < 9; index++) {
            tripRows.add(row("kg:from-" + index, "From " + index, "kg:to-" + index, "To " + index, 1));
        }

        when(trips.findPopularDirections(eq(TripStatus.PUBLISHED), any(OffsetDateTime.class)))
                .thenReturn(tripRows);
        when(cargoRequests.findPopularDirections(eq(CargoRequestStatus.OPEN), any(OffsetDateTime.class)))
                .thenReturn(List.of(
                        row("kg:bishkek", "Бишкек", "kg:naryn", "Нарын", 1),
                        row("kg:osh", "Ош", "kg:uzgen", "Өзгөн", 1)));

        PopularDirectionsServiceImpl service = new PopularDirectionsServiceImpl(trips, cargoRequests);
        List<PopularDirectionResponse> items = service.findPopularDirections().items();

        assertEquals(8, items.size());
        assertEquals("kg:bishkek", items.get(0).from().localityKey());
        assertEquals("kg:naryn", items.get(0).to().localityKey());
        assertEquals(4L, items.get(0).publicationCount());
        assertEquals("kg:osh", items.get(1).from().localityKey());
        assertEquals(2L, items.get(1).publicationCount());
    }

    private static PopularDirectionCount row(String fromKey, String fromName,
                                               String toKey, String toName, long count) {
        return new PopularDirectionCount(fromKey, fromName, toKey, toName, count);
    }
}
