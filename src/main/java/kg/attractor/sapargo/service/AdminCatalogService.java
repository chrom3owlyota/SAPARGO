package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.AdminCatalogItemResponse;
import kg.attractor.sapargo.dto.CatalogItemCreateRequest;
import kg.attractor.sapargo.dto.CatalogItemUpdateRequest;
import kg.attractor.sapargo.models.enums.CatalogKind;

import java.util.List;
import java.util.UUID;

public interface AdminCatalogService {
    List<AdminCatalogItemResponse> list(CatalogKind kind);

    AdminCatalogItemResponse create(CatalogItemCreateRequest request);

    AdminCatalogItemResponse update(UUID id, CatalogItemUpdateRequest request);

    void delete(UUID id);
}
