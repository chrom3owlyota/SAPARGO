package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import kg.attractor.sapargo.models.enums.ContactMethod;
import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.FreeTransportMode;
import kg.attractor.sapargo.models.enums.FreeTransportPriceUnit;
import kg.attractor.sapargo.models.enums.FreeTransportStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record FreeTransportResponse(
        UUID id, String publicId,
        UserSummaryResponse driver,
        PublicVehicleResponse vehicle,
        FreeTransportMode mode,
        LocationResponse from,
        LocationResponse to,
        LocationResponse area,
        OffsetDateTime availableFrom,
        OffsetDateTime availableUntil,
        String conditions,
        FreeTransportPriceUnit priceUnit,
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price,
        FreeTransportStatus status,
        boolean active,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        ContactMethod contactMethod,
        boolean allowsPets
) {
    public FreeTransportResponse(UUID id, String publicId, UserSummaryResponse driver, PublicVehicleResponse vehicle, FreeTransportMode mode, LocationResponse from, LocationResponse to, LocationResponse area, OffsetDateTime availableFrom, OffsetDateTime availableUntil, String conditions, FreeTransportPriceUnit priceUnit, BigDecimal price, FreeTransportStatus status, boolean active, OffsetDateTime createdAt, OffsetDateTime updatedAt, ContactMethod contactMethod) {
        this(id, publicId, driver, vehicle, mode, from, to, area, availableFrom, availableUntil, conditions, priceUnit, price, status, active, createdAt, updatedAt, contactMethod, false);
    }

    public FreeTransportResponse(UUID id, String publicId, UserSummaryResponse driver,
            PublicVehicleResponse vehicle, FreeTransportMode mode, LocationResponse from, LocationResponse to,
            LocationResponse area, OffsetDateTime availableFrom, OffsetDateTime availableUntil, String conditions,
            FreeTransportPriceUnit priceUnit, BigDecimal price, FreeTransportStatus status, boolean active,
            OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this(id, publicId, driver, vehicle, mode, from, to, area, availableFrom, availableUntil, conditions,
                priceUnit, price, status, active, createdAt, updatedAt, null);
    }

}
