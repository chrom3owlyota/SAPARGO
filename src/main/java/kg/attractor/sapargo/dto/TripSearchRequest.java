package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record TripSearchRequest(
        @NotBlank String fromLocalityKey,
        @NotBlank String toLocalityKey,
        @NotNull LocalDate departureDate,
        boolean parcelsOnly
) {
}