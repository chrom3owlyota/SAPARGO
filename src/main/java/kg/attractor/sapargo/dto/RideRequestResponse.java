package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.VehicleType;
import io.swagger.v3.oas.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.ContactMethod;
import kg.attractor.sapargo.models.enums.RideRequestStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record RideRequestResponse(
        UUID id, String publicId,
        UserSummaryResponse passenger,
        LocationResponse from,
        LocationResponse to,
        OffsetDateTime departureAt,
        int passengers,
        boolean baggage,
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal desiredPrice,
        String comment,
        ContactMethod contactMethod,
        RideRequestStatus status,
        boolean active,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        VehicleType vehicleType
) {
    public RideRequestResponse(UUID id, String publicId, UserSummaryResponse passenger, LocationResponse from,
            LocationResponse to, OffsetDateTime departureAt, int passengers, boolean baggage, BigDecimal desiredPrice,
            String comment, ContactMethod contactMethod, RideRequestStatus status, boolean active,
            OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this(id, publicId, passenger, from, to, departureAt, passengers, baggage, desiredPrice, comment,
                contactMethod, status, active, createdAt, updatedAt, null);
    }
}
