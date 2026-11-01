package kg.attractor.sapargo.storage;

import kg.attractor.sapargo.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PhotoStorageServiceTest {
    @TempDir
    Path temporaryDirectory;

    private PhotoStorageService storage;

    @BeforeEach
    void setUp() {
        storage = new PhotoStorageService(temporaryDirectory.toString());
    }

    @Test
    void detectsFormatFromBytesRatherThanFilenameOrClaimedMimeType() throws IOException {
        byte[] png = pngBytes();
        var stored = storage.store(new MockMultipartFile("files", "picture.jpg", "text/plain", png));

        assertEquals("image/png", stored.contentType());
        assertTrue(stored.storageKey().endsWith(".png"));
        assertTrue(Files.exists(storage.pathFor(stored.storageKey())));
        assertFalse(stored.storageKey().contains("picture"));
    }

    @Test
    void rejectsFileWithUnsupportedBytesEvenWhenItsNameLooksLikeAnImage() {
        MockMultipartFile file = new MockMultipartFile("files", "photo.jpg", "image/jpeg", "not-an-image".getBytes());
        ApiException error = assertThrows(ApiException.class, () -> storage.store(file));
        assertEquals("photo_invalid_format", error.getCode());
        assertDirectoryEmpty();
    }

    @Test
    void rejectsBrokenPngContent() {
        byte[] signatureThenGarbage = new byte[] {
                (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10,
                0, 0, 0, 13, 'I', 'H', 'D', 'R', 0, 0, 0, 1
        };
        MockMultipartFile file = new MockMultipartFile("files", "photo.png", "image/png", signatureThenGarbage);
        ApiException error = assertThrows(ApiException.class, () -> storage.store(file));
        assertEquals("photo_invalid_content", error.getCode());
        assertDirectoryEmpty();
    }

    @Test
    void rejectsFilesLargerThanFiveMebibytesBeforeWritingThem() {
        byte[] oversized = new byte[(int) PhotoStorageService.MAX_FILE_SIZE + 1];
        MockMultipartFile file = new MockMultipartFile("files", "large.png", "image/png", oversized);
        ApiException error = assertThrows(ApiException.class, () -> storage.store(file));
        assertEquals("photo_too_large", error.getCode());
        assertEquals(413, error.getStatus().value());
        assertDirectoryEmpty();
    }

    @Test
    void rejectsCallerSuppliedPaths() {
        assertThrows(ApiException.class, () -> storage.pathFor("../../etc/passwd"));
        assertThrows(ApiException.class, () -> storage.pathFor(UUID.randomUUID() + ".txt"));
    }

    @Test
    void orphanCleanupKeepsReferencedImageAndRemovesOrphans() throws IOException {
        var stored = storage.store(new MockMultipartFile("files", "photo.png", "image/png", pngBytes()));
        String orphan = UUID.randomUUID() + ".jpg";
        Files.write(temporaryDirectory.resolve(orphan), new byte[] {1, 2, 3});
        Files.write(temporaryDirectory.resolve(".upload-old.tmp"), new byte[] {1});

        storage.cleanupOrphans(List.of(stored.storageKey()));

        assertTrue(Files.exists(storage.pathFor(stored.storageKey())));
        assertFalse(Files.exists(temporaryDirectory.resolve(orphan)));
        assertFalse(Files.exists(temporaryDirectory.resolve(".upload-old.tmp")));
    }

    @Test
    void quarantinedDeletionCanBeRestoredIfDatabaseTransactionRollsBack() throws IOException {
        var stored = storage.store(new MockMultipartFile("files", "photo.png", "image/png", pngBytes()));
        String quarantine = storage.quarantineForDelete(stored.storageKey());

        assertFalse(Files.exists(storage.pathFor(stored.storageKey())));
        assertTrue(Files.exists(temporaryDirectory.resolve(quarantine)));

        storage.restoreQuarantinedDelete(stored.storageKey(), quarantine);
        assertTrue(Files.exists(storage.pathFor(stored.storageKey())));
        assertFalse(Files.exists(temporaryDirectory.resolve(quarantine)));
    }

    @Test
    void completedDeletionRemovesQuarantinedFile() throws IOException {
        var stored = storage.store(new MockMultipartFile("files", "photo.png", "image/png", pngBytes()));
        String quarantine = storage.quarantineForDelete(stored.storageKey());
        storage.finalizeQuarantinedDelete(quarantine);

        assertFalse(Files.exists(storage.pathFor(stored.storageKey())));
        assertFalse(Files.exists(temporaryDirectory.resolve(quarantine)));
    }

    @Test
    void startupCleanupRestoresQuarantinedFileWhenMetadataStillReferencesIt() throws IOException {
        var stored = storage.store(new MockMultipartFile("files", "photo.png", "image/png", pngBytes()));
        String quarantine = storage.quarantineForDelete(stored.storageKey());
        storage.cleanupOrphans(List.of(stored.storageKey()));

        assertTrue(Files.exists(storage.pathFor(stored.storageKey())));
        assertFalse(Files.exists(temporaryDirectory.resolve(quarantine)));
    }

    @Test
    void startupCleanupRemovesQuarantinedFileWhenMetadataNoLongerReferencesIt() throws IOException {
        var stored = storage.store(new MockMultipartFile("files", "photo.png", "image/png", pngBytes()));
        String quarantine = storage.quarantineForDelete(stored.storageKey());
        storage.cleanupOrphans(List.of());

        assertFalse(Files.exists(storage.pathFor(stored.storageKey())));
        assertFalse(Files.exists(temporaryDirectory.resolve(quarantine)));
    }

    private byte[] pngBytes() throws IOException {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    @Test
    void rejectsWebpWithHeadersButNoImageData() {
        byte[] bytes = java.util.HexFormat.of().parseHex("5249464612000000574542505650384c050000002f0000000000");
        var file = new MockMultipartFile("files", "broken.webp", "image/webp", bytes);
        assertEquals("photo_invalid_content", assertThrows(ApiException.class, () -> storage.store(file)).getCode());
        assertDirectoryEmpty();
    }

    @Test
    void acceptsDecodedLosslessAndLossyWebp() {
        for (String encoded : List.of(
                "UklGRh4AAABXRUJQVlA4TBEAAAAvAUAAAAdQvEJVpv+BiOh/AAA=",
                "UklGRjQAAABXRUJQVlA4ICgAAABwAQCdASoCAAIAAUAmJZgCdAF1AAD+7gpn+xfsD+JZ1eHbmyLSAAAA")) {
            var file = new MockMultipartFile("files", "photo.webp", "image/webp",
                    java.util.Base64.getDecoder().decode(encoded));
            assertEquals("image/webp", storage.store(file).contentType());
        }
    }

    private void assertDirectoryEmpty() {
        try (var files = Files.list(temporaryDirectory)) {
            assertEquals(0, files.count());
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
    }
}
