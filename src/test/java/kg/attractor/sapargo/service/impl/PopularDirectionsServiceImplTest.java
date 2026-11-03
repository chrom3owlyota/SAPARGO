package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.PopularDirectionCount;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.repository.PopularDirectionsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PopularDirectionsServiceImplTest {
    @Mock private PopularDirectionsRepository directions;

    @Test
    void usesRequestedRoleAndKeepsRepositoryCounts() {
        var service = new PopularDirectionsServiceImpl(directions);
        for (String role : List.of("client", "driver")) {
            when(directions.find(eq(role), any(OffsetDateTime.class), eq(8)))
                    .thenReturn(List.of(new PopularDirectionCount("kg:bishkek", "Бишкек", "kg:naryn", "Нарын", 3L)));
            var items = service.findPopularDirections(role).items();
            assertEquals(1, items.size());
            assertEquals("kg:bishkek", items.get(0).from().localityKey());
            assertEquals("kg:naryn", items.get(0).to().localityKey());
            assertEquals(3L, items.get(0).publicationCount());
        }
    }

    @Test
    void rejectsUnknownRoleBeforeQuerying() {
        var service = new PopularDirectionsServiceImpl(directions);
        assertThrows(ApiException.class, () -> service.findPopularDirections("admin"));
        verifyNoInteractions(directions);
    }
}
