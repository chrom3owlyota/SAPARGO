package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.CatalogItemResponse;
import kg.attractor.sapargo.models.enums.CatalogKind;

import java.util.List;

public interface CatalogService {
    List<CatalogItemResponse> active(CatalogKind kind);

    String requireActive(CatalogKind kind, String code, String field);
}
