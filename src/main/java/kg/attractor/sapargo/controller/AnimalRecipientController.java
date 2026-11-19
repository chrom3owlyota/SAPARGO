package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AnimalRecipientResponse;
import kg.attractor.sapargo.dto.AnimalRecipientUpdateRequest;
import kg.attractor.sapargo.service.impl.AnimalRecipientService;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Перевозка животных")
@RestController
@RequestMapping("/api/animal-requests/{id}/recipient")
public class AnimalRecipientController {
    private final AnimalRecipientService service;

    public AnimalRecipientController(AnimalRecipientService service) { this.service = service; }

    @Operation(summary = "Посмотреть данные получателя животного",
            description = "Данные доступны отправителю и выбранному водителю по правилам раскрытия контактов.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @GetMapping
    public AnimalRecipientResponse get(@PathVariable UUID id) { return service.get(id); }

    @Operation(summary = "Изменить данные получателя животного",
            description = "Отправитель может изменить получателя до выбора водителя и времени отправления.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @PatchMapping
    public AnimalRecipientResponse update(@PathVariable UUID id,
                                          @Valid @RequestBody AnimalRecipientUpdateRequest request) {
        return service.update(id, request.recipient());
    }
}
