package kg.attractor.sapargo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record SeatsUpdateRequest(
        @NotNull @Min(0) @Max(Integer.MAX_VALUE) @Digits(integer = 10, fraction = 0)
        @Schema(type = "integer", format = "int32") BigDecimal offeredSeats
) {}
