package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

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

@Tag(name = "Администрирование · Отмены")
@RestController
public class AdminCancellationReviewController {
    private final AdminCancellationReviewService reviews;

    public AdminCancellationReviewController(AdminCancellationReviewService reviews) {
        this.reviews = reviews;
    }

    @Operation(summary = "Найти дела по отменам",
            description = "Только ADMIN. `status` (`OPEN`/`CLOSED`, необязательно), `page`, `size` 1..50. 200 `PageResponse<CancellationReviewSummaryResponse>`, новые изменения сначала.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (invalid_request)")
    @GetMapping("/api/admin/cancellation-reviews")
    public PageResponse<CancellationReviewSummaryResponse> search(
            @RequestParam(required = false) CancellationReviewStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reviews.search(status, page, size);
    }

    @Operation(summary = "Открыть дело об отменах",
            description = "Только ADMIN. 200 `CancellationReviewResponse`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна")
    @GetMapping("/api/admin/cancellation-reviews/{id}")
    public CancellationReviewResponse findById(@PathVariable UUID id) {
        return reviews.findById(id);
    }

    @Operation(summary = "Принять решение по делу",
            description = "Только ADMIN. `CancellationDecisionRequest`. 200 `CancellationReviewResponse`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (review_closed, restriction_already_active, cannot_restrict_admin)")
    @PostMapping("/api/admin/cancellation-reviews/{id}/decision")
    public CancellationReviewResponse decide(@PathVariable UUID id,
                                             @Valid @RequestBody CancellationDecisionRequest request) {
        return reviews.decide(id, request);
    }

    @Operation(summary = "Исключить отмену из расчёта",
            description = "Только ADMIN. `ReasonRequest`. 200 `CancellationResponse`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Проверьте параметры и поля запроса (validation_failed)")
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна")
    @ApiResponse(responseCode = "409", description = "Запрос конфликтует с текущим состоянием (invalid_state)")
    @PostMapping("/api/admin/cancellations/{id}/excuse")
    public CancellationResponse excuse(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return reviews.excuse(id, request);
    }

    @Operation(summary = "Посмотреть статистику отмен пользователя",
            description = "Только ADMIN. 200 `UserCancellationStatsResponse`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Запись не найдена или недоступна")
    @GetMapping("/api/admin/users/{id}/cancellations")
    public UserCancellationStatsResponse forUser(@PathVariable UUID id) {
        return reviews.forUser(id);
    }
}