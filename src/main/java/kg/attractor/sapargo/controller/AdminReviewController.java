package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AdminReviewDetailsResponse;
import kg.attractor.sapargo.dto.AdminReviewResponse;
import kg.attractor.sapargo.dto.PageResponse;
import kg.attractor.sapargo.dto.ReasonRequest;
import kg.attractor.sapargo.models.enums.ReviewStatus;
import kg.attractor.sapargo.service.AdminReviewService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class AdminReviewController {
    private final AdminReviewService reviews;

    public AdminReviewController(AdminReviewService reviews) {
        this.reviews = reviews;
    }

    @GetMapping("/api/admin/reviews")
    public PageResponse<AdminReviewResponse> search(
            @RequestParam(required = false) UUID authorId,
            @RequestParam(required = false) UUID recipientId,
            @RequestParam(required = false) Integer rating,
            @RequestParam(required = false) ReviewStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reviews.search(authorId, recipientId, rating, status, page, size);
    }

    @GetMapping("/api/admin/reviews/{id}")
    public AdminReviewDetailsResponse findById(@PathVariable UUID id) {
        return reviews.findById(id);
    }

    @PostMapping("/api/admin/reviews/{id}/hide")
    public AdminReviewDetailsResponse hide(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return reviews.hide(id, request);
    }
}
