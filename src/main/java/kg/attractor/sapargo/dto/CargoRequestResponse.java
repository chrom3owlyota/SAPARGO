package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import kg.attractor.sapargo.models.enums.ContactMethod;
import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record CargoRequestResponse(
        UUID id, String publicId, UserSummaryResponse client, LocationResponse from, LocationResponse to, OffsetDateTime departureAt,
        String vehicleType, String cargoType,
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal weightKg,
        String dimensions, @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal budget,
        String comment, int loaders, CargoRequestStatus status, boolean acceptingOffers,
        OffsetDateTime createdAt, OffsetDateTime updatedAt,
        CargoRequestKind requestType, String animalType, Integer animalCount,
        ContactMethod contactMethod,
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal lengthM,
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal widthM,
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal heightM,
        String serviceCategory
) {
    public CargoRequestResponse(UUID id, String publicId, UserSummaryResponse client, LocationResponse from,
                                LocationResponse to, OffsetDateTime departureAt, String vehicleType, String cargoType,
                                BigDecimal weightKg, String dimensions, BigDecimal budget, String comment, int loaders,
                                CargoRequestStatus status, boolean acceptingOffers, OffsetDateTime createdAt,
                                OffsetDateTime updatedAt, CargoRequestKind requestType, String animalType,
                                Integer animalCount, ContactMethod contactMethod, BigDecimal lengthM,
                                BigDecimal widthM, BigDecimal heightM) {
        this(id, publicId, client, from, to, departureAt, vehicleType, cargoType, weightKg, dimensions, budget,
                comment, loaders, status, acceptingOffers, createdAt, updatedAt, requestType, animalType,
                animalCount, contactMethod, lengthM, widthM, heightM, null);
    }

    public CargoRequestResponse(UUID id, String publicId, UserSummaryResponse client, LocationResponse from,
                                LocationResponse to, OffsetDateTime departureAt, String vehicleType, String cargoType,
                                BigDecimal weightKg, String dimensions, BigDecimal budget, String comment, int loaders,
                                CargoRequestStatus status, boolean acceptingOffers, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                                CargoRequestKind requestType, String animalType, Integer animalCount, ContactMethod contactMethod) {
        this(id, publicId, client, from, to, departureAt, vehicleType, cargoType, weightKg, dimensions, budget,
                comment, loaders, status, acceptingOffers, createdAt, updatedAt, requestType, animalType,
                animalCount, contactMethod, null, null, null);
    }

    public CargoRequestResponse(UUID id, String publicId, UserSummaryResponse client, LocationResponse from,
                                LocationResponse to, OffsetDateTime departureAt, String vehicleType, String cargoType,
                                BigDecimal weightKg, String dimensions, BigDecimal budget, String comment, int loaders,
                                CargoRequestStatus status, boolean acceptingOffers, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                                CargoRequestKind requestType, String animalType, Integer animalCount) {
        this(id, publicId, client, from, to, departureAt, vehicleType, cargoType, weightKg, dimensions, budget,
                comment, loaders, status, acceptingOffers, createdAt, updatedAt, requestType, animalType,
                animalCount, null);
    }

    public CargoRequestResponse(UUID id, String publicId, UserSummaryResponse client, LocationResponse from, LocationResponse to,
                                OffsetDateTime departureAt, String vehicleType, String cargoType, BigDecimal weightKg,
                                String dimensions, BigDecimal budget, String comment, int loaders, CargoRequestStatus status,
                                boolean acceptingOffers, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this(id, publicId, client, from, to, departureAt, vehicleType, cargoType, weightKg, dimensions, budget, comment,
                loaders, status, acceptingOffers, createdAt, updatedAt, CargoRequestKind.CARGO, null, null);
    }
}