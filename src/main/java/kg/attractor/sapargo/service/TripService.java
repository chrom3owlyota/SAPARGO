package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.TripCreateRequest;
import kg.attractor.sapargo.dto.TripSearchRequest;
import kg.attractor.sapargo.models.Trip;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

public interface TripService {
    @Transactional(readOnly = true)
    List<Trip> search(TripSearchRequest request);

    Trip create(TripCreateRequest request);

    @Transactional(readOnly = true)
    List<Trip> findMyTrips();

    @Transactional(readOnly = true)
    Trip findById(UUID id);
}