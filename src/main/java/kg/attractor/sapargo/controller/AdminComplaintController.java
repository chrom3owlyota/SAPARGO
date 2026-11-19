package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.models.enums.ComplaintReason;
import kg.attractor.sapargo.models.enums.ComplaintStatus;
import kg.attractor.sapargo.service.impl.ComplaintService;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;

@Tag(name = "Администрирование · Жалобы")
@RestController
@RequestMapping("/api/admin/complaints")
public class AdminComplaintController {
    private final ComplaintService complaints;

    public AdminComplaintController(ComplaintService complaints) {
        this.complaints = complaints;
    }

    @Operation(summary = "Найти жалобы",
            description = "Только ADMIN. Очередь. Поиск `q` по именам участников, тексту или ID жалобы. Необязательные фильтры `status`, `reason` и `date` (YYYY-MM-DD, дата подачи по Бишкеку).")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping
    public PageResponse<ComplaintResponse> queue(@RequestParam(required = false) ComplaintStatus status,
            @RequestParam(required = false) ComplaintReason reason, @RequestParam(required = false) LocalDate date,
            @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return complaints.queue(status, reason, date, q, page, size);
    }

    @Operation(summary = "Посмотреть жалобу",
            description = "Только ADMIN. Подробности, идентификаторы заказа и обоих участников.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/{id}")
    public ComplaintResponse details(@PathVariable UUID id) {
        return complaints.details(id);
    }

    @Operation(summary = "Взять жалобу на рассмотрение",
            description = "Только ADMIN. Взять новую жалобу на рассмотрение.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PostMapping("/{id}/review")
    public ComplaintResponse review(@PathVariable UUID id) {
        return complaints.review(id);
    }

    @Operation(summary = "Вынести решение по жалобе",
            description = "Только ADMIN. Закрыть с результатом и пояснением.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PostMapping("/{id}/close")
    public ComplaintResponse close(@PathVariable UUID id, @Valid @RequestBody ComplaintDecision decision) {
        return complaints.close(id, decision);
    }
}
