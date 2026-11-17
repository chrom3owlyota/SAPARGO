package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.models.enums.ComplaintReason;
import kg.attractor.sapargo.models.enums.ComplaintStatus;
import kg.attractor.sapargo.service.impl.ComplaintService;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/complaints")
public class AdminComplaintController {
    private final ComplaintService complaints;

    public AdminComplaintController(ComplaintService complaints) {
        this.complaints = complaints;
    }

    @GetMapping
    public PageResponse<ComplaintResponse> queue(@RequestParam(required = false) ComplaintStatus status,
            @RequestParam(required = false) ComplaintReason reason, @RequestParam(required = false) LocalDate date,
            @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return complaints.queue(status, reason, date, q, page, size);
    }

    @GetMapping("/{id}")
    public ComplaintResponse details(@PathVariable UUID id) {
        return complaints.details(id);
    }

    @PostMapping("/{id}/review")
    public ComplaintResponse review(@PathVariable UUID id) {
        return complaints.review(id);
    }

    @PostMapping("/{id}/close")
    public ComplaintResponse close(@PathVariable UUID id, @Valid @RequestBody ComplaintDecision decision) {
        return complaints.close(id, decision);
    }
}
