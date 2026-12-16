package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kg.attractor.sapargo.models.enums.CatalogKind;

import kg.attractor.sapargo.models.CatalogItem;

import java.util.List;

public record CatalogItemCreateRequest(
        @NotNull CatalogKind kind,
        @NotBlank @Size(max = 30) String code,
        @NotBlank @Size(max = 100) String nameRu,
        @NotBlank @Size(max = 100) String nameKy,
        @Min(0) @Max(9999) Integer sortOrder,
        Boolean active,
        List<@NotBlank @Size(max = 30) String> appliesTo,
        @Min(1) @Max(CatalogItem.MAX_PASSENGERS) Integer maxPassengers
) {
}
