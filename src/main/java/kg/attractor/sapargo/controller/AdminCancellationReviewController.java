package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.CancellationDecisionRequest;
import kg.attractor.sapargo.dto.CancellationResponse;
import kg.attractor.sapargo.dto.CancellationReviewResponse;
import kg.attractor.sapargo.dto.CancellationReviewSummaryResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.dto.UserCancellationStatsResponse;
import kg.attractor.sapargo.models.enums.CancellationReviewStatus;
import kg.attractor.sapargo.service.impl.AdminCancellationReviewService;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
public class AdminCancellationReviewController {
    private final AdminCancellationReviewService reviews;

    public AdminCancellationReviewController(AdminCancellationReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/api/admin/cancellation-reviews")
    public PageResponse<CancellationReviewSummaryResponse> search(
            @RequestParam(required = false) CancellationReviewStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reviews.search(status, page, size);
    }

    @GetMapping("/api/admin/cancellation-reviews/{id}")
    public CancellationReviewResponse findById(@PathVariable UUID id) {
        return reviews.findById(id);
    }

    @PostMapping("/api/admin/cancellation-reviews/{id}/decision")
    public CancellationReviewResponse decide(@PathVariable UUID id,
                                             @Valid @RequestBody CancellationDecisionRequest request) {
        return reviews.decide(id, request);
    }

    @PostMapping("/api/admin/cancellations/{id}/excuse")
    public CancellationResponse excuse(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return reviews.excuse(id, request);
    }

    @GetMapping("/api/admin/users/{id}/cancellations")
    public UserCancellationStatsResponse forUser(@PathVariable UUID id) {
        return reviews.forUser(id);
    }
}