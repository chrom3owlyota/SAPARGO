package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.FreeTransportRequestStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record FreeTransportRequestResponse(
        UUID id, String publicId,
        UUID freeTransportId,
        UserSummaryResponse client,
        LocalDate date,
        String description,
        String comment,
        FreeTransportRequestStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        BigDecimal agreedPrice,
        boolean departed,
        ItemSize size
) {
    public FreeTransportRequestResponse(UUID id, String publicId, UUID freeTransportId, UserSummaryResponse client, LocalDate date, String description, String comment, FreeTransportRequestStatus status, OffsetDateTime createdAt, OffsetDateTime updatedAt, BigDecimal agreedPrice, boolean departed) {
        this(id, publicId, freeTransportId, client, date, description, comment, status, createdAt, updatedAt, agreedPrice, departed, null);
    }

}
