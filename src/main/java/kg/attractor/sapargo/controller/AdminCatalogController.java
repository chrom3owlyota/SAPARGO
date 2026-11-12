package kg.attractor.sapargo.controller;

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

@RestController
public class AdminCatalogController {
    private final AdminCatalogService catalog;

    public AdminCatalogController(AdminCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/api/admin/catalog")
    public List<AdminCatalogItemResponse> list(@RequestParam(required = false) CatalogKind kind) {
        return catalog.list(kind);
    }

    @PostMapping("/api/admin/catalog")
    @ApiResponse(responseCode = "201", description = "Элемент справочника создан", useReturnTypeSchema = true)
    public ResponseEntity<AdminCatalogItemResponse> create(@Valid @RequestBody CatalogItemCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalog.create(request));
    }

    @PatchMapping("/api/admin/catalog/{id}")
    public AdminCatalogItemResponse update(@PathVariable UUID id, @Valid @RequestBody CatalogItemUpdateRequest request) {
        return catalog.update(id, request);
    }

    @DeleteMapping("/api/admin/catalog/{id}")
    @ApiResponse(responseCode = "204", description = "Элемент удалён")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        catalog.delete(id);
        return ResponseEntity.noContent().build();
    }
}
