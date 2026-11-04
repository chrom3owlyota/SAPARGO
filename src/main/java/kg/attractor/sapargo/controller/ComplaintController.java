package kg.attractor.sapargo.controller;

import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.*;
import kg.attractor.sapargo.service.impl.ComplaintService;
import kg.attractor.sapargo.service.ComplaintSubmissionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/complaints")
public class ComplaintController {
    private final ComplaintService complaints;

    private final ComplaintSubmissionService submissions;

    public ComplaintController(ComplaintService complaints, ComplaintSubmissionService submissions) {
        this.submissions = submissions;
        this.complaints = complaints;
    }

    @GetMapping("/orders")
    public PageResponse<AdminOrderSummaryResponse> orders(@RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "20") int size) {
        return complaints.eligible(page, size);
    }

    @GetMapping
    public PageResponse<ComplaintResponse> mine(@RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        return complaints.mine(page, size);
    }

    @GetMapping("/{id}")
    public ComplaintResponse details(@PathVariable UUID id) {
        return complaints.mine(id);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ComplaintResponse create(@Valid @RequestBody ComplaintRequest request) {
        return complaints.create(request);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ComplaintResponse createWithPhotos(@Valid @RequestPart("complaint") ComplaintRequest request,
            @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        return submissions.submit(request, files);
    }
}
