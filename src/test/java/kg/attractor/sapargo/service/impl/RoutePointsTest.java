package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.LocationRequest;
import kg.attractor.sapargo.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RoutePointsTest {

    @Test
    void samePointIsRejectedOnDestination() {
        ApiException error = assertThrows(ApiException.class,
                () -> RoutePoints.requireDifferent(point("Бишкек", 42.8746, 74.5698), point("Бишкек", 42.8746, 74.5698)));
        assertEquals("validation_failed", error.getCode());
        assertEquals("same_as_from", error.getFieldErrors().get("to"));
    }

    @Test
    void pointsCloserThanFiftyMetersAreTheSamePlace() {
        assertThrows(ApiException.class,
                () -> RoutePoints.requireDifferent(point("Бишкек", 42.8746, 74.5698), point("Бишкек", 42.8749, 74.5698)));
    }

    @Test
    void twoDifferentAddressesInOneCityAreAccepted() {
        assertDoesNotThrow(() -> RoutePoints.requireDifferent(
                point("Бишкек, Чуй 120", 42.8765, 74.6031), point("Бишкек, Манаса 40", 42.8563, 74.5866)));
    }

    @Test
    void missingPointIsLeftToOtherChecks() {
        assertDoesNotThrow(() -> RoutePoints.requireDifferent(null, point("Бишкек", 42.8746, 74.5698)));
    }

    private static LocationRequest point(String label, double latitude, double longitude) {
        return new LocationRequest(label, BigDecimal.valueOf(latitude), BigDecimal.valueOf(longitude),
                "kg:bishkek", "Бишкек");
    }
}
