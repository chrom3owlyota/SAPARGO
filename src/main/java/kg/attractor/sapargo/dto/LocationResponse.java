package kg.attractor.sapargo.dto;

import java.math.BigDecimal;

public record LocationResponse(
        String label,
        BigDecimal latitude,
        BigDecimal longitude,
        String localityKey,
        String localityName
) {
}