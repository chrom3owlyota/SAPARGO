package kg.attractor.sapargo.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record MyActivityResponse(
        String id, String publicId, String type, String group, String status, String statusType,
        boolean publication, boolean hasOrder, Route route,
        String price, String priceKind, String priceUnit, String description, String weightKg,
        LocalDate date, OffsetDateTime departureAt, Period period,
        UserSummaryResponse person, PublicVehicleResponse vehicle,
        int offerCount, int requestCount, int confirmedCount,
        String targetType, UUID targetId, String action, ReviewTarget review, UUID reviewTripId, String dimensions,
        boolean hasSeparateParcelPrice, String parcelPrice) {

    public record Route(String mode, LocationResponse from, LocationResponse to, LocationResponse area) { }
    public record Period(OffsetDateTime availableFrom, OffsetDateTime availableUntil) { }
    public record ReviewTarget(String type, UUID id, UserSummaryResponse recipient) { }
}
