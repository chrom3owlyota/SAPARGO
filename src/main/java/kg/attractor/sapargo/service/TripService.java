package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.TripCreateRequest;
import kg.attractor.sapargo.models.Trip;

public interface TripService {
    Trip create(TripCreateRequest request);
}
