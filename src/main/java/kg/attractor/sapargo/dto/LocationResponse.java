package kg.attractor.sapargo.dto;

import java.math.BigDecimal;

public record LocationResponse(String label, double latitude, double longitude,
                               String localityKey, String localityName) {
    public LocationResponse(String label, BigDecimal latitude, BigDecimal longitude,
                            String localityKey, String localityName) {
        this(label, latitude.doubleValue(), longitude.doubleValue(), localityKey, localityName);
    }
}
