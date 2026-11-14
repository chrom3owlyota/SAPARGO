package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AnimalRecipientResponse;
import kg.attractor.sapargo.dto.AnimalRecipientUpdateRequest;
import kg.attractor.sapargo.service.impl.AnimalRecipientService;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/animal-requests/{id}/recipient")
public class AnimalRecipientController {
    private final AnimalRecipientService service;

    public AnimalRecipientController(AnimalRecipientService service) { this.service = service; }

    @Operation(summary = "Закрытые данные получателя: отправитель или выбранный водитель")
    @GetMapping
    public AnimalRecipientResponse get(@PathVariable UUID id) { return service.get(id); }

    @Operation(summary = "Изменить получателя до выбора водителя: только отправитель")
    @PatchMapping
    public AnimalRecipientResponse update(@PathVariable UUID id,
                                          @Valid @RequestBody AnimalRecipientUpdateRequest request) {
        return service.update(id, request.recipient());
    }
}
