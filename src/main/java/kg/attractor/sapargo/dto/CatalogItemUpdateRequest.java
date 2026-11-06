package kg.attractor.sapargo.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record CatalogItemUpdateRequest(
        @Size(max = 100) String nameRu,
        @Size(max = 100) String nameKy,
        @Min(0) @Max(9999) Integer sortOrder,
        Boolean active
) {
}
