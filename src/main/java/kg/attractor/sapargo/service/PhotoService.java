package kg.attractor.sapargo.service;

import kg.attractor.sapargo.dto.PhotoResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.enums.PhotoOwnerType;
import kg.attractor.sapargo.storage.PhotoStorageService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class PhotoService {
    private final PhotoMetadataService metadata;
    private final PhotoStorageService storage;
    private final UserService users;

    public PhotoService(PhotoMetadataService metadata, PhotoStorageService storage,
                        UserService users) {
        this.metadata = metadata;
        this.storage = storage;
        this.users = users;
    }

    public List<PhotoResponse> list(PhotoOwnerType type, UUID ownerId) {
        return metadata.list(type, ownerId, currentUserIdOrNull());
    }

    public List<PhotoResponse> upload(PhotoOwnerType type, UUID ownerId, List<MultipartFile> files) {
        UUID actorId = users.getCurrentUser().getId();
        if (files == null || files.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "photo_required");
        if (files.size() > PhotoMetadataService.MAX_OBJECT_PHOTOS || (type == PhotoOwnerType.PROFILE && files.size() != 1)) {
            throw new ApiException(HttpStatus.CONFLICT, "photo_limit_reached");
        }
        List<PhotoStorageService.StoredPhoto> stored = new ArrayList<>();
        try {
            for (MultipartFile file : files) stored.add(storage.store(file));
            PhotoMetadataService.SaveResult result = metadata.saveAll(type, ownerId, actorId, stored);
            if (type == PhotoOwnerType.COMPLAINT && TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_ROLLED_BACK) stored.forEach(file -> storage.deleteQuietly(file.storageKey()));
                    }
                });
            }
            result.removedKeys().forEach(storage::deleteQuietly);
            return result.photos();
        } catch (RuntimeException exception) {
            stored.forEach(file -> storage.deleteQuietly(file.storageKey()));
            throw exception;
        }
    }

    public PhotoResponse replace(UUID photoId, MultipartFile file) {
        UUID actorId = users.getCurrentUser().getId();
        PhotoStorageService.StoredPhoto stored = storage.store(file);
        try {
            PhotoMetadataService.ReplaceResult result = metadata.replace(photoId, actorId, stored);
            storage.deleteQuietly(result.removedKey());
            return result.photo();
        } catch (RuntimeException exception) {
            storage.deleteQuietly(stored.storageKey());
            throw exception;
        }
    }

    public void delete(UUID photoId) {
        UUID actorId = users.getCurrentUser().getId();
        metadata.delete(photoId, actorId);
    }

    public PhotoContent content(UUID photoId) {
        PhotoMetadataService.PhotoAccess access = metadata.getReadablePhoto(photoId, currentUserIdOrNull());
        Resource resource;
        try {
            resource = new FileSystemResource(storage.pathFor(access.storageKey()));
            if (!resource.exists() || !resource.isReadable()) {
                throw new ApiException(HttpStatus.NOT_FOUND, "not_found");
            }
        } catch (ApiException exception) {
            throw exception;
        }
        return new PhotoContent(resource, access.contentType(), access.sizeBytes());
    }

    private UUID currentUserIdOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken
                || "anonymousUser".equals(authentication.getPrincipal())) return null;
        return users.findOptionalByEmail(authentication.getName()).map(user -> user.getId()).orElse(null);
    }

    public record PhotoContent(Resource resource, String contentType, long sizeBytes) { }
}
