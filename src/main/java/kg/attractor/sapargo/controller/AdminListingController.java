package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AdminListingResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.models.enums.ListingType;
import kg.attractor.sapargo.service.AdminListingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Администрирование · Объявления")
@RestController
public class AdminListingController {
    private final AdminListingService listings;

    public AdminListingController(AdminListingService listings) {
        this.listings = listings;
    }

    @Operation(summary = "Найти объявления",
            description = "Только ADMIN. type, authorId, status, removed, q, page, size. 200 страница AdminListingResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/api/admin/listings")
    public PageResponse<AdminListingResponse> search(
            @RequestParam(required = false) ListingType type,
            @RequestParam(required = false) UUID authorId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean removed,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return listings.search(type, authorId, status, removed, q, page, size);
    }

    @Operation(summary = "Получить объявление", description = "Только ADMIN.")
    @ApiResponse(responseCode = "200", description = "Объявление", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена (not_found)")
    @GetMapping("/api/admin/listings/{type}/{id}")
    public AdminListingResponse findById(@PathVariable ListingType type, @PathVariable UUID id) {
        return listings.findById(type, id);
    }

    @Operation(summary = "Снять объявление с публикации",
            description = "Только ADMIN. `{\"reason\":\"...\"}`. 200 AdminListingResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed, invalid_request)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @PostMapping("/api/admin/listings/{type}/{id}/remove")
    public AdminListingResponse remove(@PathVariable ListingType type, @PathVariable UUID id,
                                       @Valid @RequestBody ReasonRequest request) {
        return listings.remove(type, id, request);
    }
}
