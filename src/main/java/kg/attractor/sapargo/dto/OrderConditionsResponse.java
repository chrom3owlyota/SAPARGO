package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record OrderConditionsResponse(
        LocationResponse from,
        LocationResponse to,
        LocationResponse area,
        OffsetDateTime departureAt,
        LocalDate date,
        @Schema(type = "string") @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price,
        String priceUnit,
        Integer passengers,
        String description,
        String comment,
        PublicVehicleResponse vehicle
) {
}
