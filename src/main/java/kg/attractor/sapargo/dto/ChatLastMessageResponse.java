package kg.attractor.sapargo.dto;

import java.time.OffsetDateTime;

public record ChatLastMessageResponse(long id, String text, boolean mine, boolean automatic, OffsetDateTime createdAt) {
}