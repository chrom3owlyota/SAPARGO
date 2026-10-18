package kg.attractor.sapargo.dto;

import java.math.BigDecimal;

public record RatingResponse(BigDecimal average, long count) {
}
