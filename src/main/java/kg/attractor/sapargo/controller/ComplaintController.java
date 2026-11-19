package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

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

@Tag(name = "Жалобы")
@RestController
@RequestMapping("/api/complaints")
public class ComplaintController {
    private final ComplaintService complaints;

    private final ComplaintSubmissionService submissions;

    public ComplaintController(ComplaintService complaints, ComplaintSubmissionService submissions) {
        this.submissions = submissions;
        this.complaints = complaints;
    }

    @Operation(summary = "Найти заказы, по которым можно подать жалобу",
            description = "Выбрать свой заказ. В истории конкретного заказа доступность подачи обозначает поле `canComplain`.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/orders")
    public PageResponse<AdminOrderSummaryResponse> orders(@RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "20") int size) {
        return complaints.eligible(page, size);
    }

    @Operation(summary = "Посмотреть свои жалобы",
            description = "Свои жалобы, начиная с новых.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping
    public PageResponse<ComplaintResponse> mine(@RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        return complaints.mine(page, size);
    }

    @Operation(summary = "Открыть свою жалобу",
            description = "Обращение автора, статус, результат и пояснение.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping("/{id}")
    public ComplaintResponse details(@PathVariable UUID id) {
        return complaints.mine(id);
    }

    @Operation(summary = "Подать жалобу",
            description = "Участник заказа отправляет причину и описание. Используйте application/json для обращения без файлов или multipart/form-data для JSON-части complaint и вложений files.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ComplaintResponse create(@Valid @RequestBody ComplaintRequest request) {
        return complaints.create(request);
    }

    @Operation(summary = "Подать жалобу с вложениями",
            description = "Участник заказа отправляет причину и описание. Используйте application/json для обращения без файлов или multipart/form-data для JSON-части complaint и вложений files.")
    @ApiResponse(responseCode = "201", description = "Созданная запись", useReturnTypeSchema = true)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ComplaintResponse createWithPhotos(@Valid @RequestPart("complaint") ComplaintRequest request,
            @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        return submissions.submit(request, files);
    }
}
