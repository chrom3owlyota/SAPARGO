package kg.attractor.sapargo.controller;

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

@RestController
@RequestMapping("/api/photos")
public class PhotoController {
    private final PhotoService photos;

    public PhotoController(PhotoService photos) {
        this.photos = photos;
    }

    @GetMapping
    public List<PhotoResponse> list(@RequestParam PhotoOwnerType ownerType,
                                    @RequestParam UUID ownerId) {
        return photos.list(ownerType, ownerId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ApiResponse(responseCode = "201", description = "Фотографии загружены", useReturnTypeSchema = true)
    public ResponseEntity<List<PhotoResponse>> upload(
            @RequestParam PhotoOwnerType ownerType,
            @RequestParam(required = false) UUID ownerId,
            @RequestParam("files") List<MultipartFile> files) {
        return ResponseEntity.status(201).body(photos.upload(ownerType, ownerId, files));
    }

    @PutMapping(value = "/{photoId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PhotoResponse replace(@PathVariable UUID photoId, @RequestParam("file") MultipartFile file) {
        return photos.replace(photoId, file);
    }

    @DeleteMapping("/{photoId}")
    @ApiResponse(responseCode = "204", description = "Фотография удалена")
    public ResponseEntity<Void> delete(@PathVariable UUID photoId) {
        photos.delete(photoId);
        return ResponseEntity.noContent().build();
    }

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
