package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.TripCreateRequest;
import kg.attractor.sapargo.models.Trip;

public interface TripService {
    Trip findEntity(java.util.UUID id);
    Trip lockEntity(java.util.UUID id);

    Trip create(TripCreateRequest request);
    Trip update(Trip trip, TripCreateRequest request);
}
