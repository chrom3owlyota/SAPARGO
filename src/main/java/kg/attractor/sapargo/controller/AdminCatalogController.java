package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AdminCatalogItemResponse;
import kg.attractor.sapargo.dto.CatalogItemCreateRequest;
import kg.attractor.sapargo.dto.CatalogItemUpdateRequest;
import kg.attractor.sapargo.models.enums.CatalogKind;
import kg.attractor.sapargo.service.AdminCatalogService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Администрирование · Справочники")
@RestController
public class AdminCatalogController {
    private final AdminCatalogService catalog;

    public AdminCatalogController(AdminCatalogService catalog) {
        this.catalog = catalog;
    }

    @Operation(summary = "Получить значения справочников",
            description = "Только ADMIN. необязательный `kind`. 200 массив AdminCatalogItemResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/api/admin/catalog")
    public List<AdminCatalogItemResponse> list(@RequestParam(required = false) CatalogKind kind) {
        return catalog.list(kind);
    }

    @Operation(summary = "Добавить значение в справочник",
            description = "Только ADMIN. CatalogItemCreateRequest. 201 AdminCatalogItemResponse.")
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (catalog_read_only, catalog_code_taken)")
    @PostMapping("/api/admin/catalog")
    @ApiResponse(responseCode = "201", description = "Элемент справочника создан", useReturnTypeSchema = true)
    public ResponseEntity<AdminCatalogItemResponse> create(@Valid @RequestBody CatalogItemCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalog.create(request));
    }

    @Operation(summary = "Изменить значение справочника",
            description = "Только ADMIN. CatalogItemUpdateRequest. 200 AdminCatalogItemResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (catalog_read_only)")
    @PatchMapping("/api/admin/catalog/{id}")
    public AdminCatalogItemResponse update(@PathVariable UUID id, @Valid @RequestBody CatalogItemUpdateRequest request) {
        return catalog.update(id, request);
    }

    @Operation(summary = "Удалить значение справочника",
            description = "Только ADMIN. 204 без тела.")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (catalog_read_only, catalog_item_system, catalog_item_in_use)")
    @DeleteMapping("/api/admin/catalog/{id}")
    @ApiResponse(responseCode = "204", description = "Элемент удалён")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        catalog.delete(id);
        return ResponseEntity.noContent().build();
    }
}
