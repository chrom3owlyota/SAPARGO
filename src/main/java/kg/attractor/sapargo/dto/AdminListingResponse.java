package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.ListingType;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AdminListingResponse(
        ListingType type,
        UUID id, String publicId,
        UserSummaryResponse author,
        String status,
        String from,
        String to,
        OffsetDateTime departureAt,
        LocalDate date,
        OffsetDateTime createdAt,
        boolean active,
        boolean removed,
        OffsetDateTime removedAt,
        String removalReason,
        boolean authorRestricted,
        boolean visibleInSearch,
        String link,
        String price,
        boolean hasSeparateParcelPrice,
        String parcelPrice
) {
}
