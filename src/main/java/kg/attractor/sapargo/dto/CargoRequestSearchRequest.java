package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import kg.attractor.sapargo.models.enums.VehicleType;

import java.time.LocalDate;

public record CargoRequestSearchRequest(
        @NotBlank String fromLocalityKey,
        @NotBlank String toLocalityKey,
        @NotNull LocalDate departureDate,
        @NotNull VehicleType vehicleType
) {
}
