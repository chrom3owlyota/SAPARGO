package kg.attractor.sapargo.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ReviewResponse(UUID id, UserSummaryResponse author, int rating, String text,
                             OffsetDateTime createdAt) {
}
