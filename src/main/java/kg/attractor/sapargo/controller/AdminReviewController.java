package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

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

@Tag(name = "Администрирование · Отзывы")
@RestController
public class AdminReviewController {
    private final AdminReviewService reviews;

    public AdminReviewController(AdminReviewService reviews) {
        this.reviews = reviews;
    }

    @Operation(summary = "Найти отзывы",
            description = "Только ADMIN. authorId, recipientId, rating, status, page, size. 200 страница AdminReviewResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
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

    @Operation(summary = "Открыть отзыв для модерации",
            description = "Только ADMIN. 200 AdminReviewDetailsResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @GetMapping("/api/admin/reviews/{id}")
    public AdminReviewDetailsResponse findById(@PathVariable UUID id) {
        return reviews.findById(id);
    }

    @Operation(summary = "Снять отзыв с публикации",
            description = "Только ADMIN. `{\"reason\":\"...\"}`. 200 AdminReviewDetailsResponse.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна (not_found)")
    @PostMapping("/api/admin/reviews/{id}/hide")
    public AdminReviewDetailsResponse hide(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return reviews.hide(id, request);
    }
}
