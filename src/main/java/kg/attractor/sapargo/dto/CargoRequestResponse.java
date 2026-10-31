package kg.attractor.sapargo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import kg.attractor.sapargo.models.enums.AnimalType;
import kg.attractor.sapargo.models.enums.CargoRequestKind;
import kg.attractor.sapargo.models.enums.CargoRequestStatus;
import kg.attractor.sapargo.models.enums.VehicleType;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record CargoRequestResponse(
        UUID id, UserSummaryResponse client, LocationResponse from, LocationResponse to, OffsetDateTime departureAt,
        VehicleType vehicleType, String cargoType,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal weightKg,
        String dimensions, @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal budget,
        String comment, int loaders, CargoRequestStatus status, boolean acceptingOffers,
        OffsetDateTime createdAt, OffsetDateTime updatedAt,
        CargoRequestKind requestType, AnimalType animalType, Integer animalCount
) {
    public CargoRequestResponse(UUID id, UserSummaryResponse client, LocationResponse from, LocationResponse to,
                                OffsetDateTime departureAt, VehicleType vehicleType, String cargoType, BigDecimal weightKg,
                                String dimensions, BigDecimal budget, String comment, int loaders, CargoRequestStatus status,
                                boolean acceptingOffers, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this(id, client, from, to, departureAt, vehicleType, cargoType, weightKg, dimensions, budget, comment,
                loaders, status, acceptingOffers, createdAt, updatedAt, CargoRequestKind.CARGO, null, null);
    }
}
