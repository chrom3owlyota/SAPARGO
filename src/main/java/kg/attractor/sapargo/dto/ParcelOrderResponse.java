package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.VehicleType;
import io.swagger.v3.oas.annotations.media.Schema;

import kg.attractor.sapargo.models.enums.ContactMethod;
import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.ParcelOrderStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ParcelOrderResponse(
        UUID id, String publicId,
        UserSummaryResponse sender,
        LocationResponse from,
        LocationResponse to,
        String category,
        String description,
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal weightKg,
        String dimensions,
        LocalDate date,
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal budget,
        ParcelOrderStatus status,
        boolean active,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        ContactMethod contactMethod,
        VehicleType vehicleType,
        @JsonFormat(pattern = "HH:mm") LocalTime time,
        ItemSize size
) {
    public ParcelOrderResponse(UUID id, String publicId, UserSummaryResponse sender, LocationResponse from, LocationResponse to, String category, String description, BigDecimal weightKg, String dimensions, LocalDate date, BigDecimal budget, ParcelOrderStatus status, boolean active, OffsetDateTime createdAt, OffsetDateTime updatedAt, ContactMethod contactMethod, VehicleType vehicleType, LocalTime time) {
        this(id, publicId, sender, from, to, category, description, weightKg, dimensions, date, budget, status, active, createdAt, updatedAt, contactMethod, vehicleType, time, null);
    }

    public ParcelOrderResponse(UUID id, String publicId, UserSummaryResponse sender, LocationResponse from,
            LocationResponse to, String category, String description, BigDecimal weightKg, String dimensions,
            LocalDate date, BigDecimal budget, ParcelOrderStatus status, boolean active, OffsetDateTime createdAt,
            OffsetDateTime updatedAt, ContactMethod contactMethod, VehicleType vehicleType) {
        this(id, publicId, sender, from, to, category, description, weightKg, dimensions, date, budget, status,
                active, createdAt, updatedAt, contactMethod, vehicleType, null);
    }
    public ParcelOrderResponse(UUID id, String publicId, UserSummaryResponse sender, LocationResponse from,
            LocationResponse to, String category, String description, BigDecimal weightKg, String dimensions,
            LocalDate date, BigDecimal budget, ParcelOrderStatus status, boolean active, OffsetDateTime createdAt,
            OffsetDateTime updatedAt, ContactMethod contactMethod) {
        this(id, publicId, sender, from, to, category, description, weightKg, dimensions, date, budget, status,
                active, createdAt, updatedAt, contactMethod, null);
    }
    public ParcelOrderResponse(UUID id, String publicId, UserSummaryResponse sender, LocationResponse from,
            LocationResponse to, String category, String description, BigDecimal weightKg, String dimensions,
            LocalDate date, BigDecimal budget, ParcelOrderStatus status, boolean active, OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {
        this(id, publicId, sender, from, to, category, description, weightKg, dimensions, date, budget, status,
                active, createdAt, updatedAt, null);
    }

}
