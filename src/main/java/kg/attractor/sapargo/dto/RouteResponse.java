package kg.attractor.sapargo.dto;

import java.util.List;

public record RouteResponse(Geometry geometry, long distanceMeters, long durationSeconds) {
    public record Geometry(String type, List<List<Double>> coordinates) {
    }
}