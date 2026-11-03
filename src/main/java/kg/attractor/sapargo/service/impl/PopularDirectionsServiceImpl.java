package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.DirectionPointResponse;
import kg.attractor.sapargo.dto.PopularDirectionResponse;
import kg.attractor.sapargo.dto.PopularDirectionsResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.repository.PopularDirectionsRepository;
import kg.attractor.sapargo.service.PopularDirectionsService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class PopularDirectionsServiceImpl implements PopularDirectionsService {
    private static final int MAX_DIRECTIONS = 8;
    private final PopularDirectionsRepository directions;

    public PopularDirectionsServiceImpl(PopularDirectionsRepository directions) {
        this.directions = directions;
    }

    @Override
    public PopularDirectionsResponse findPopularDirections(String role) {
        if (!Set.of("client", "driver").contains(role)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        return new PopularDirectionsResponse(directions.find(role, OffsetDateTime.now(), MAX_DIRECTIONS).stream()
                .map(item -> new PopularDirectionResponse(
                        new DirectionPointResponse(item.fromLocalityKey(), item.fromLocalityName()),
                        new DirectionPointResponse(item.toLocalityKey(), item.toLocalityName()),
                        item.publicationCount()))
                .toList());
    }
}
