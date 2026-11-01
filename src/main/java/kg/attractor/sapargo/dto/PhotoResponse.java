package kg.attractor.sapargo.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PhotoResponse(
        UUID id,
        String url,
        String contentType,
        long sizeBytes,
        OffsetDateTime createdAt
) {
    public static PhotoResponse from(UUID id, String contentType, long sizeBytes, OffsetDateTime createdAt) {
        return new PhotoResponse(id, "/api/photos/" + id + "/content", contentType, sizeBytes, createdAt);
    }
}
