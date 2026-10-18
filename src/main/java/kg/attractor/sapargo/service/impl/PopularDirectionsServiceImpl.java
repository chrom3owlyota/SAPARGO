package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.DirectionPointResponse;
import kg.attractor.sapargo.dto.PopularDirectionCount;
import kg.attractor.sapargo.dto.PopularDirectionResponse;
import kg.attractor.sapargo.dto.PopularDirectionsResponse;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.TripStatus;
import kg.attractor.sapargo.repository.CargoRequestRepository;
import kg.attractor.sapargo.repository.TripRepository;
import kg.attractor.sapargo.service.PopularDirectionsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class PopularDirectionsServiceImpl implements PopularDirectionsService {
    private static final int DAYS_TO_COUNT = 30;
    private static final int MAX_DIRECTIONS = 8;

    private final TripRepository trips;
    private final CargoRequestRepository cargoRequests;

    public PopularDirectionsServiceImpl(TripRepository trips, CargoRequestRepository cargoRequests) {
        this.trips = trips;
        this.cargoRequests = cargoRequests;
    }

    @Override
    public PopularDirectionsResponse findPopularDirections() {
        OffsetDateTime since = OffsetDateTime.now().minusDays(DAYS_TO_COUNT);
        Map<DirectionKey, DirectionAggregate> aggregated = new LinkedHashMap<>();

        trips.findPopularDirections(TripStatus.PUBLISHED, since)
                .forEach(item -> add(aggregated, item));
        cargoRequests.findPopularDirections(CargoRequestStatus.OPEN, since)
                .forEach(item -> add(aggregated, item));

        List<PopularDirectionResponse> items = aggregated.entrySet().stream()
                .sorted(Map.Entry.<DirectionKey, DirectionAggregate>comparingByValue(
                                Comparator.comparingLong(DirectionAggregate::count).reversed())
                        .thenComparing(entry -> entry.getKey().fromKey())
                        .thenComparing(entry -> entry.getKey().toKey()))
                .limit(MAX_DIRECTIONS)
                .map(entry -> {
                    DirectionKey key = entry.getKey();
                    DirectionAggregate value = entry.getValue();
                    return new PopularDirectionResponse(
                            new DirectionPointResponse(key.fromKey(), value.fromName()),
                            new DirectionPointResponse(key.toKey(), value.toName()),
                            value.count());
                })
                .toList();

        return new PopularDirectionsResponse(items);
    }

    private static void add(Map<DirectionKey, DirectionAggregate> aggregated, PopularDirectionCount item) {
        DirectionKey key = new DirectionKey(item.fromLocalityKey(), item.toLocalityKey());
        DirectionAggregate aggregate = aggregated.computeIfAbsent(key,
                ignored -> new DirectionAggregate(item.fromLocalityName(), item.toLocalityName(), 0));
        aggregate.increment(item.publicationCount() == null ? 0 : item.publicationCount());
        aggregate.preferNames(item.fromLocalityName(), item.toLocalityName());
    }

    private record DirectionKey(String fromKey, String toKey) {
    }

    private static final class DirectionAggregate {
        private String fromName;
        private String toName;
        private long count;

        private DirectionAggregate(String fromName, String toName, long count) {
            this.fromName = fromName;
            this.toName = toName;
            this.count = count;
        }

        private void increment(long amount) {
            count += amount;
        }

        private void preferNames(String candidateFrom, String candidateTo) {
            if ((fromName == null || fromName.isBlank()) && candidateFrom != null && !candidateFrom.isBlank()) {
                fromName = candidateFrom;
            }
            if ((toName == null || toName.isBlank()) && candidateTo != null && !candidateTo.isBlank()) {
                toName = candidateTo;
            }
        }

        private String fromName() {
            return fromName;
        }

        private String toName() {
            return toName;
        }

        private long count() {
            return count;
        }
    }
}
