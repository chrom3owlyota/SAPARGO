package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.CatalogKind;

public record CatalogItemResponse(CatalogKind kind, String code, String nameRu, String nameKy, int sortOrder) {
}
