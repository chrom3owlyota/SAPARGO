package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotNull;
import kg.attractor.sapargo.models.enums.FavoriteListingType;

import java.util.UUID;

public record FavoriteCreateRequest(
        @NotNull FavoriteListingType listingType,
        @NotNull UUID listingId
) {
}