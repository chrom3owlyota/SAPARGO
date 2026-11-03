package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.PopularDirectionsResponse;

public interface PopularDirectionsService {
    PopularDirectionsResponse findPopularDirections(String role);
}
