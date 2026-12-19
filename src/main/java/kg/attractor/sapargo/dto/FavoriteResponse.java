package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.FavoriteListingType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record FavoriteResponse(
        UUID id,
        FavoriteListingType listingType,
        UUID listingId,
        CargoRequestKind requestType,
        OffsetDateTime addedAt,
        boolean available,
        String title,
        String status,
        String from,
        String to,
        String price,
        String priceUnit,
        String state,
        OffsetDateTime departureAt,
        LocalDate date,
        BigDecimal weightKg,
        Integer passengers,
        Integer offeredSeats,
        boolean hasSeparateParcelPrice,
        String parcelPrice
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
                null,
                addedAt,
                false,
                "Объявление недоступно",
                "UNAVAILABLE",
                null,
                null,
                null,
                null,
                "DELETED",
                null,
                null,
                null,
                null,
                null,
                false,
                null
        );
    }
}