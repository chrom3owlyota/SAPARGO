package kg.attractor.sapargo.dto;

import kg.attractor.sapargo.models.enums.CatalogKind;

import java.util.List;

public record CatalogItemResponse(CatalogKind kind, String code, String nameRu, String nameKy, int sortOrder,
                                  boolean active, List<String> appliesTo, Integer maxPassengers) {
}
