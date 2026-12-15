package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.CatalogKind;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdminCatalogItemResponse(
        UUID id,
        CatalogKind kind,
        String code,
        String nameRu,
        String nameKy,
        boolean active,
        boolean system,
        boolean editable,
        int sortOrder,
        List<String> appliesTo,
        Integer maxPassengers,
        long usageCount,
        boolean deletable,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        UserSummaryResponse updatedBy
) {
}
