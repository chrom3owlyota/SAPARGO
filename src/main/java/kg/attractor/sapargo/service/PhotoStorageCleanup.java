package kg.attractor.sapargo.service;

import kg.attractor.sapargo.storage.PhotoStorageService;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class PhotoStorageCleanup {
    private final PhotoMetadataService metadata;
    private final PhotoStorageService storage;

    public PhotoStorageCleanup(PhotoMetadataService metadata, PhotoStorageService storage) {
        this.metadata = metadata;
        this.storage = storage;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void removeOrphanFiles() {
        storage.cleanupOrphans(metadata.allStorageKeys());
    }
}
