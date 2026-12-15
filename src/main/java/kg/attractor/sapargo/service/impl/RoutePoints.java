package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.util.Map;

public final class RoutePoints {
    static final double SAME_POINT_KM = 0.05;

    private RoutePoints() {}

    public static void requireDifferent(LocationRequest from, LocationRequest to) {
        if (from == null || to == null || from.latitude() == null || from.longitude() == null
                || to.latitude() == null || to.longitude() == null) {
            return;
        }
        double distance = MapServiceImpl.distanceKm(from.latitude().doubleValue(), from.longitude().doubleValue(),
                to.latitude().doubleValue(), to.longitude().doubleValue());
        if (distance < SAME_POINT_KM) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("to", "same_as_from"));
        }
    }
}
