package kg.attractor.sapargo.dto;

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
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price,
        String priceUnit,
        Integer passengers,
        String description,
        String comment,
        PublicVehicleResponse vehicle
) {
}
