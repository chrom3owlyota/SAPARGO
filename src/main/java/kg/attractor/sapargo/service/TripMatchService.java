package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.TripMatchesResponse;

import java.util.UUID;

public interface TripMatchService {
    TripMatchesResponse findMatches(UUID tripId);
}
