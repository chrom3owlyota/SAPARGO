package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.CatalogItemResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CatalogItem;
import kg.attractor.sapargo.models.enums.CatalogKind;
import kg.attractor.sapargo.models.enums.CatalogUsage;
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
                .map(CatalogServiceImpl::response)
                .toList();
    }

    @Override
    public List<CatalogItemResponse> labels(CatalogKind kind) {
        return items.findByKindOrderBySortOrderAscCodeAsc(kind).stream()
                .map(CatalogServiceImpl::response)
                .toList();
    }

    @Override
    public String requireActive(CatalogKind kind, String code, String field) {
        String value = code == null ? null : code.trim();
        if (value == null || !items.existsByKindAndCodeAndActiveTrue(kind, value)) {
            throw invalid(field);
        }
        return value;
    }

    @Override
    public String requireApplicable(CatalogKind kind, String code, String usage, String field) {
        String value = code == null ? null : code.trim();
        CatalogItem item = value == null ? null : items.findByKindAndCode(kind, value).orElse(null);
        if (item == null || !item.isActive() || (usage != null && !item.getAppliesTo().contains(usage))) {
            throw invalid(field);
        }
        return value;
    }

    @Override
    public int maxPassengers(String vehicleType) {
        if (vehicleType == null) return CatalogItem.MAX_PASSENGERS;
        return items.findByKindAndCode(CatalogKind.VEHICLE_TYPE, vehicleType)
                .map(CatalogItem::getMaxPassengers)
                .orElse(CatalogItem.MAX_PASSENGERS);
    }

    @Override
    public boolean cargoVehicle(String code) {
        if (code == null) return false;
        return items.findByKindAndCode(CatalogKind.VEHICLE_TYPE, code)
                .map(item -> item.getAppliesTo().contains(CatalogUsage.CARGO)
                        && !item.getAppliesTo().contains(CatalogUsage.PASSENGER))
                .orElse(false);
    }

    private static ApiException invalid(String field) {
        return new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of(field, "invalid"));
    }

    private static CatalogItemResponse response(CatalogItem item) {
        return new CatalogItemResponse(item.getKind(), item.getCode(), item.getNameRu(), item.getNameKy(),
                item.getSortOrder(), item.isActive(), List.copyOf(item.getAppliesTo()), item.getMaxPassengers());
    }
}
