package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record AnimalCountRequest(
        @NotNull @Digits(integer = 5, fraction = 0) @Min(1) @Max(AnimalCountRequest.MAX_COUNT) BigDecimal animalCount
) {
    public static final int MAX_COUNT = 10_000;
}
