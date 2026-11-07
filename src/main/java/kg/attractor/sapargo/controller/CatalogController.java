package kg.attractor.sapargo.controller;

import kg.attractor.sapargo.dto.CatalogItemResponse;
import kg.attractor.sapargo.models.enums.CatalogKind;
import kg.attractor.sapargo.service.CatalogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class CatalogController {
    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/api/catalog")
    public List<CatalogItemResponse> active(@RequestParam CatalogKind kind,
                                          @RequestParam(defaultValue = "false") boolean includeInactive) {
        return includeInactive ? catalog.labels(kind) : catalog.active(kind);
    }
}
