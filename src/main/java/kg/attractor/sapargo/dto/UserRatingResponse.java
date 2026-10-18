package kg.attractor.sapargo.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record UserRatingResponse(UUID userId, BigDecimal average, long count) {
}
