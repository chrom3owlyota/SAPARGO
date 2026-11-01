package kg.attractor.sapargo.controller;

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

@RestController
public class AdminListingController {
    private final AdminListingService listings;

    public AdminListingController(AdminListingService listings) {
        this.listings = listings;
    }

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

    @PostMapping("/api/admin/listings/{type}/{id}/remove")
    public AdminListingResponse remove(@PathVariable ListingType type, @PathVariable UUID id,
                                       @Valid @RequestBody ReasonRequest request) {
        return listings.remove(type, id, request);
    }
}
