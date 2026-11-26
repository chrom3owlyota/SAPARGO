package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kg.attractor.sapargo.dto.AnimalRecipientResponse;
import kg.attractor.sapargo.dto.AnimalRecipientUpdateRequest;
import kg.attractor.sapargo.service.impl.DeliveryRecipientService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@Tag(name = "Получатель посылки или груза")
@RequestMapping("/api/{kind}/{id}/recipient")
public class DeliveryRecipientController {
    private final DeliveryRecipientService service;

    public DeliveryRecipientController(DeliveryRecipientService service) {
        this.service = service;
    }

    @Operation(summary = "Посмотреть получателя посылки или груза",
            description = "Контакты доступны отправителю и только подтверждённому водителю. Ответ не кешируется.")
    @ApiResponse(responseCode = "200", description = "Получатель; у старых заявок поля могут быть пустыми", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Заявка не найдена или контакты недоступны пользователю")
    @GetMapping
    public ResponseEntity<AnimalRecipientResponse> get(
            @Parameter(schema = @Schema(allowableValues = {"cargo-requests", "parcel-orders", "parcel-requests", "free-transport-requests"}))
            @PathVariable String kind, @PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.get(kind, id));
    }

    @Operation(summary = "Изменить получателя посылки или груза",
            description = "Только отправитель, до подтверждения участия водителя и закрытия заявки. SENDER сохраняет снимок контактов отправителя; OTHER требует имя и телефон.")
    @ApiResponse(responseCode = "200", description = "Получатель сохранён", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Ошибка у полей recipient.name, recipient.phone или recipient.phoneCountry")
    @ApiResponse(responseCode = "409", description = "Редактирование получателя уже закрыто")
    @PatchMapping
    public ResponseEntity<AnimalRecipientResponse> update(
            @Parameter(schema = @Schema(allowableValues = {"cargo-requests", "parcel-orders", "parcel-requests", "free-transport-requests"}))
            @PathVariable String kind, @PathVariable UUID id,
            @Valid @RequestBody AnimalRecipientUpdateRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.update(kind, id, request.recipient()));
    }
}
