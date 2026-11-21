package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import kg.attractor.sapargo.dto.CatalogItemResponse;
import kg.attractor.sapargo.models.enums.CatalogKind;
import kg.attractor.sapargo.service.CatalogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Справочники")
@RestController
public class CatalogController {
    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @Operation(summary = "Получить значения выбранного справочника",
            description = "Все. `kind` обязателен. 200 массив CatalogItemResponse, только активные.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/api/catalog")
    public List<CatalogItemResponse> active(@RequestParam CatalogKind kind,
                                          @RequestParam(defaultValue = "false") boolean includeInactive) {
        return includeInactive ? catalog.labels(kind) : catalog.active(kind);
    }
}
