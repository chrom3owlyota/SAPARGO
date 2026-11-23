package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.FavoriteListingType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record FavoriteResponse(
        UUID id,
        FavoriteListingType listingType,
        UUID listingId,
        OffsetDateTime addedAt,
        boolean available,
        String title,
        String status,
        String from,
        String to,
        String price,
        String priceUnit,
        String state
) {
    public static FavoriteResponse unavailable(
            UUID id,
            FavoriteListingType listingType,
            UUID listingId,
            OffsetDateTime addedAt
    ) {
        return new FavoriteResponse(
                id,
                listingType,
                listingId,
                addedAt,
                false,
                "Объявление недоступно",
                "UNAVAILABLE",
                null,
                null,
                null,
                null,
                "DELETED"
        );
    }
}