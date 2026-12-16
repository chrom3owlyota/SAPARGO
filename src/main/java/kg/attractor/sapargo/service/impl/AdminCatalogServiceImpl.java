package kg.attractor.sapargo.service.impl;

import kg.attractor.sapargo.dto.AdminCatalogItemResponse;
import kg.attractor.sapargo.dto.CatalogItemCreateRequest;
import kg.attractor.sapargo.dto.CatalogItemUpdateRequest;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.CatalogItem;
import kg.attractor.sapargo.models.User;
import kg.attractor.sapargo.models.enums.AdminActionType;
import kg.attractor.sapargo.models.enums.AdminTargetType;
import kg.attractor.sapargo.models.enums.CatalogKind;
import kg.attractor.sapargo.models.enums.CatalogUsage;
import kg.attractor.sapargo.repository.CatalogItemRepository;
import kg.attractor.sapargo.repository.CatalogUsageRepository;
import kg.attractor.sapargo.service.AdminActionService;
import kg.attractor.sapargo.service.AdminCatalogService;
import kg.attractor.sapargo.service.UserService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

import static kg.attractor.sapargo.service.impl.OfferMapper.conflict;
import static kg.attractor.sapargo.service.impl.OfferMapper.toBishkek;
import static kg.attractor.sapargo.service.impl.OfferMapper.toSummary;

@Service
@Transactional(readOnly = true)
public class AdminCatalogServiceImpl implements AdminCatalogService {
    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{1,29}");

    private final CatalogItemRepository items;
    private final CatalogUsageRepository usage;
    private final AdminActionService actions;
    private final UserService users;

    public AdminCatalogServiceImpl(CatalogItemRepository items, CatalogUsageRepository usage,
                                   AdminActionService actions, UserService users) {
        this.items = items;
        this.usage = usage;
        this.actions = actions;
        this.users = users;
    }

    @Override
    public List<AdminCatalogItemResponse> list(CatalogKind kind) {
        List<CatalogItem> found = kind == null ? items.findAllByOrderByKindAscSortOrderAscCodeAsc()
                : items.findByKindOrderBySortOrderAscCodeAsc(kind);
        Map<CatalogKind, Map<String, Long>> counts = new EnumMap<>(CatalogKind.class);
        return found.stream().map(item -> response(item,
                counts.computeIfAbsent(item.getKind(), usage::usage).getOrDefault(item.getCode(), 0L))).toList();
    }

    @Override
    @Transactional
    public AdminCatalogItemResponse create(CatalogItemCreateRequest request) {
        User admin = users.getCurrentUser();
        requireEditable(request.kind());
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(code).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("code", "invalid"));
        }
        if (items.existsByKindAndCode(request.kind(), code)) throw conflict("catalog_code_taken");

        CatalogItem item = new CatalogItem();
        item.setKind(request.kind());
        item.setCode(code);
        item.setNameRu(request.nameRu().trim());
        item.setNameKy(request.nameKy().trim());
        item.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        item.setActive(request.active() == null || request.active());
        item.setAppliesTo(applicability(request.kind(), request.appliesTo()));
        item.setMaxPassengers(passengerLimit(item, request.maxPassengers()));
        item.setUpdatedBy(admin);
        try {
            items.saveAndFlush(item);
        } catch (DataIntegrityViolationException exception) {
            throw conflict("catalog_code_taken");
        }

        Map<String, Object> changes = new LinkedHashMap<>();
        changes.put("code", item.getCode());
        changes.put("nameRu", item.getNameRu());
        changes.put("nameKy", item.getNameKy());
        changes.put("sortOrder", item.getSortOrder());
        changes.put("active", item.isActive());
        if (!item.getAppliesTo().isEmpty()) changes.put("appliesTo", item.getAppliesTo());
        if (item.getMaxPassengers() != null) changes.put("maxPassengers", item.getMaxPassengers());
        actions.record(admin, AdminActionType.CATALOG_ITEM_CREATED, AdminTargetType.CATALOG_ITEM,
                item.getKind().name(), item.getId(), null, null, changes);
        return response(item, 0);
    }

    @Override
    @Transactional
    public AdminCatalogItemResponse update(UUID id, CatalogItemUpdateRequest request) {
        User admin = users.getCurrentUser();
        CatalogItem item = items.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        requireEditable(item.getKind());
        Map<String, String> errors = new LinkedHashMap<>();
        if (request.nameRu() != null && request.nameRu().isBlank()) errors.put("nameRu", "required");
        if (request.nameKy() != null && request.nameKy().isBlank()) errors.put("nameKy", "required");
        if (!errors.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", errors);

        Map<String, Object> changes = new LinkedHashMap<>();
        if (request.nameRu() != null && !request.nameRu().trim().equals(item.getNameRu())) {
            changes.put("nameRu", change(item.getNameRu(), request.nameRu().trim()));
            item.setNameRu(request.nameRu().trim());
        }
        if (request.nameKy() != null && !request.nameKy().trim().equals(item.getNameKy())) {
            changes.put("nameKy", change(item.getNameKy(), request.nameKy().trim()));
            item.setNameKy(request.nameKy().trim());
        }
        if (request.sortOrder() != null && request.sortOrder() != item.getSortOrder()) {
            changes.put("sortOrder", change(item.getSortOrder(), request.sortOrder()));
            item.setSortOrder(request.sortOrder());
        }
        if (request.appliesTo() != null) {
            List<String> appliesTo = applicability(item.getKind(), request.appliesTo());
            if (!appliesTo.equals(item.getAppliesTo())) {
                if (usage.usage(item.getKind()).getOrDefault(item.getCode(), 0L) > 0) {
                    throw conflict("catalog_applicability_locked");
                }
                changes.put("appliesTo", change(List.copyOf(item.getAppliesTo()), appliesTo));
                item.setAppliesTo(appliesTo);
            }
        }
        Integer maxPassengers = passengerLimit(item,
                request.maxPassengers() == null ? item.getMaxPassengers() : request.maxPassengers());
        if (!Objects.equals(maxPassengers, item.getMaxPassengers())) {
            changes.put("maxPassengers", change(item.getMaxPassengers(), maxPassengers));
            item.setMaxPassengers(maxPassengers);
        }
        if (request.active() != null && request.active() != item.isActive()) {
            changes.put("active", change(item.isActive(), request.active()));
            item.setActive(request.active());
        }
        if (!changes.isEmpty()) {
            item.setUpdatedBy(admin);
            items.flush();
            actions.record(admin, AdminActionType.CATALOG_ITEM_UPDATED, AdminTargetType.CATALOG_ITEM,
                    item.getKind().name(), item.getId(), null, null, changes);
        }
        return response(item, usage.usage(item.getKind()).getOrDefault(item.getCode(), 0L));
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        User admin = users.getCurrentUser();
        CatalogItem item = items.findByIdForUpdate(id).orElseThrow(OfferMapper::notFound);
        requireEditable(item.getKind());
        if (item.isSystem()) throw conflict("catalog_item_system");
        if (usage.usage(item.getKind()).getOrDefault(item.getCode(), 0L) > 0) throw conflict("catalog_item_in_use");
        try {
            items.delete(item);
            items.flush();
        } catch (DataIntegrityViolationException exception) {
            throw conflict("catalog_item_in_use");
        }
        actions.record(admin, AdminActionType.CATALOG_ITEM_DELETED, AdminTargetType.CATALOG_ITEM,
                item.getKind().name(), item.getId(), null, null,
                Map.of("code", item.getCode(), "nameRu", item.getNameRu(), "nameKy", item.getNameKy()));
    }

    private static List<String> applicability(CatalogKind kind, List<String> requested) {
        List<String> allowed = kind.applicability();
        List<String> values = requested == null ? List.of() : requested.stream().map(String::trim).distinct().toList();
        boolean invalid = allowed.isEmpty() ? !values.isEmpty()
                : values.isEmpty() || !allowed.containsAll(values);
        if (invalid) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "validation_failed", Map.of("appliesTo", "invalid"));
        }
        return new ArrayList<>(allowed.stream().filter(values::contains).toList());
    }

    private static Integer passengerLimit(CatalogItem item, Integer requested) {
        if (item.getKind() != CatalogKind.VEHICLE_TYPE || !item.getAppliesTo().contains(CatalogUsage.PASSENGER)) {
            return null;
        }
        return requested == null ? CatalogItem.MAX_PASSENGERS : requested;
    }

    private static void requireEditable(CatalogKind kind) {
        if (!kind.isEditable()) throw conflict("catalog_read_only");
    }

    private static Map<String, Object> change(Object from, Object to) {
        Map<String, Object> change = new LinkedHashMap<>();
        change.put("from", from);
        change.put("to", to);
        return change;
    }

    private static AdminCatalogItemResponse response(CatalogItem item, long used) {
        boolean editable = item.getKind().isEditable();
        return new AdminCatalogItemResponse(item.getId(), item.getKind(), item.getCode(), item.getNameRu(),
                item.getNameKy(), item.isActive(), item.isSystem(), editable, item.getSortOrder(),
                List.copyOf(item.getAppliesTo()), item.getMaxPassengers(), used,
                editable && !item.isSystem() && used == 0, toBishkek(item.getCreatedAt()),
                toBishkek(item.getUpdatedAt()), item.getUpdatedBy() == null ? null : toSummary(item.getUpdatedBy()));
    }
}
