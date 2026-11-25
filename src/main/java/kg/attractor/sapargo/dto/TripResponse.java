package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import kg.attractor.sapargo.models.enums.ContactMethod;
import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.TripStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
public record TripResponse(UUID id, String publicId, UserSummaryResponse driver, PublicVehicleResponse vehicle,
                           LocationResponse from, LocationResponse to, OffsetDateTime departureAt,
                           int offeredSeats, int availableSeats,
                           @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal pricePerPassenger,
                           boolean allowsParcels, boolean allowsBaggage,
                           boolean allowsPickupAtAddress, String pickupArea, boolean allowsSmallCargo,
                           boolean allowsAnimals, String comment, TripStatus status,
                           boolean acceptingRequests, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                           ContactMethod contactMethod,
                           @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal parcelPrice) {
    public TripResponse(UUID id, String publicId, UserSummaryResponse driver, PublicVehicleResponse vehicle,
            LocationResponse from, LocationResponse to, OffsetDateTime departureAt, int offeredSeats, int availableSeats,
            BigDecimal pricePerPassenger, boolean allowsParcels, boolean allowsBaggage, boolean allowsPickupAtAddress,
            String pickupArea, boolean allowsSmallCargo, boolean allowsAnimals, String comment, TripStatus status,
            boolean acceptingRequests, OffsetDateTime createdAt, OffsetDateTime updatedAt, ContactMethod contactMethod) {
        this(id, publicId, driver, vehicle, from, to, departureAt, offeredSeats, availableSeats, pricePerPassenger,
                allowsParcels, allowsBaggage, allowsPickupAtAddress, pickupArea, allowsSmallCargo, allowsAnimals,
                comment, status, acceptingRequests, createdAt, updatedAt, contactMethod, null);
    }
}
