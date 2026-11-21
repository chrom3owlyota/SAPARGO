package kg.attractor.sapargo.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import kg.attractor.sapargo.dto.PhotoResponse;
import kg.attractor.sapargo.models.enums.PhotoOwnerType;
import kg.attractor.sapargo.service.PhotoService;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@Tag(name = "Фотографии")
@RestController
@RequestMapping("/api/photos")
public class PhotoController {
    private final PhotoService photos;

    public PhotoController(PhotoService photos) {
        this.photos = photos;
    }

    @Operation(summary = "Посмотреть список фотографий",
            description = "Все. владелец объекта должен существовать. 200 - массив `PhotoResponse` в стабильном порядке `createdAt ASC, id ASC`. Для `PARCEL_REQUEST` список доступен только отправителю и водителю связанной поездки. постороннему возвращается 404.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Фотография или объект недоступны (not_found)")
    @GetMapping
    public List<PhotoResponse> list(@RequestParam PhotoOwnerType ownerType,
                                    @RequestParam UUID ownerId) {
        return photos.list(ownerType, ownerId);
    }

    @Operation(summary = "Загрузить фотографию",
            description = "Вошедший. `multipart/form-data`: `ownerType`, `files` (повторяемое поле. максимум 6 файлов). `ownerId` обязателен для всех типов кроме `PROFILE`. для аватара необязателен, а если передан - должен совпадать с текущим аккаунтом. 201 - массив `PhotoResponse`. Только владелец может загружать файлы. при `PROFILE` заменяется текущий аватар.")
    @ApiResponse(responseCode = "400", description = "Проверьте вложения (photo_required, photo_invalid_format, photo_invalid_content)")
    @ApiResponse(responseCode = "409", description = "Превышено разрешённое количество фотографий (photo_limit_reached)")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ApiResponse(responseCode = "201", description = "Фотографии загружены", useReturnTypeSchema = true)
    public ResponseEntity<List<PhotoResponse>> upload(
            @RequestParam PhotoOwnerType ownerType,
            @RequestParam(required = false) UUID ownerId,
            @RequestParam("files") List<MultipartFile> files) {
        return ResponseEntity.status(201).body(photos.upload(ownerType, ownerId, files));
    }

    @Operation(summary = "Заменить фотографию",
            description = "Владелец фото. `multipart/form-data`, поле `file` - ровно один файл. 200 - обновлённый `PhotoResponse`. При ошибке в формате/размере или сохранении исходная фотография остаётся действующей.")
    @ApiResponse(responseCode = "200", description = "Результат запроса", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Фотография или объект недоступны (not_found)")
    @PutMapping(value = "/{photoId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PhotoResponse replace(@PathVariable UUID photoId, @RequestParam("file") MultipartFile file) {
        return photos.replace(photoId, file);
    }

    @Operation(summary = "Удалить фотографию",
            description = "Владелец фото. 204 без тела. Файл сначала переносится во временную карантинную запись. при откате транзакции он восстанавливается, после подтверждения удаления удаляется физически. Остатки после аварийного завершения сверяются с БД при запуске.")
    @ApiResponse(responseCode = "404", description = "Фотография или объект недоступны (not_found)")
    @DeleteMapping("/{photoId}")
    @ApiResponse(responseCode = "204", description = "Фотография удалена")
    public ResponseEntity<Void> delete(@PathVariable UUID photoId) {
        photos.delete(photoId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Получить изображение",
            description = "Чтение фотографии соответствующего объекта. 200 - байты с серверным `Content-Type`, `X-Content-Type-Options: nosniff`, `Content-Disposition: inline`, `Cache-Control: no-store`. Прямая ссылка для фото `PARCEL_REQUEST` также проверяется по текущему пользователю.")
    @ApiResponse(responseCode = "200", description = "Файл фотографии в сохранённом формате", content = {
            @Content(mediaType = "image/jpeg", schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = "image/png", schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = "image/webp", schema = @Schema(type = "string", format = "binary"))
    })
    @ApiResponse(responseCode = "404", description = "Фотография или объект недоступны (not_found)")
    @GetMapping("/{photoId}/content")
    public ResponseEntity<Resource> content(@PathVariable UUID photoId) {
        PhotoService.PhotoContent photo = photos.content(photoId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .contentLength(photo.sizeBytes())
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(photo.resource());
    }
}
