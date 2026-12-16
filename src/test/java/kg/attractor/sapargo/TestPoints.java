package kg.attractor.sapargo;

import java.math.BigDecimal;

public final class TestPoints {
    private TestPoints() {}

    public static BigDecimal longitude(String label) {
        return BigDecimal.valueOf(7459 + Math.floorMod(label.hashCode(), 97), 2);
    }
}
