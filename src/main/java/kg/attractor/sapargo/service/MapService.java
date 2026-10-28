package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.PlacesResponse;
import kg.attractor.sapargo.dto.RouteResponse;

public interface MapService {
    PlacesResponse findPlaces(String query, String language);
    PlacesResponse suggestPlaces(String query, String language);
    RouteResponse findRoute(double fromLatitude, double fromLongitude, double toLatitude, double toLongitude);
}
