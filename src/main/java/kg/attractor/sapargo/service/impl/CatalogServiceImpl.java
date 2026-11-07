package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.CatalogItemResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.enums.CatalogKind;
import kg.attractor.sapargo.repository.CatalogItemRepository;
import kg.attractor.sapargo.service.CatalogService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true, noRollbackFor = ApiException.class)
public class CatalogServiceImpl implements CatalogService {
    private final CatalogItemRepository items;

    public CatalogServiceImpl(CatalogItemRepository items) {
        this.items = items;
    }

    @Override
    public List<CatalogItemResponse> active(CatalogKind kind) {
        return items.findByKindAndActiveTrueOrderBySortOrderAscCodeAsc(kind).stream()
                .map(item -> new CatalogItemResponse(item.getKind(), item.getCode(), item.getNameRu(),
                        item.getNameKy(), item.getSortOrder()))
                .toList();
    }

    @Override
    public List<CatalogItemResponse> labels(CatalogKind kind) {
        return items.findByKindOrderBySortOrderAscCodeAsc(kind).stream()
                .map(item -> new CatalogItemResponse(item.getKind(), item.getCode(), item.getNameRu(),
                        item.getNameKy(), item.getSortOrder()))
                .toList();
    }

    @Override
    public String requireActive(CatalogKind kind, String code, String field) {
        String value = code == null ? null : code.trim();
        if (value == null || !items.existsByKindAndCodeAndActiveTrue(kind, value)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of(field, "invalid"));
        }
        return value;
    }
}
