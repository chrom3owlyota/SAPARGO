package kg.attractor.sapargo.storage;

import kg.attractor.sapargo.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

@Component
public class PhotoStorageService {
    public static final long MAX_FILE_SIZE = 5L * 1024L * 1024L;
    private static final Logger log = LoggerFactory.getLogger(PhotoStorageService.class);
    private final Path root;

    public PhotoStorageService(@Value("${sapargo.photos.storage-dir:./var/photos}") String directory) {
        this.root = Path.of(directory).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.root);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot initialize photo storage directory", exception);
        }
    }

    public StoredPhoto store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "photo_required", java.util.Map.of("file", "required"));
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, "photo_too_large", java.util.Map.of("file", "photo_too_large"));
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "photo_read_failed", java.util.Map.of("file", "photo_read_failed"));
        }
        DetectedImage image = detectAndValidate(bytes);
        String storageKey = UUID.randomUUID() + image.extension();
        Path temporary = null;
        Path destination = resolve(storageKey);
        try {
            temporary = Files.createTempFile(root, ".upload-", ".tmp");
            Files.write(temporary, bytes, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, destination);
            }
            return new StoredPhoto(storageKey, image.contentType(), bytes.length);
        } catch (IOException | RuntimeException exception) {
            deleteQuietly(temporary == null ? null : temporary.getFileName().toString());
            deleteQuietly(storageKey);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "photo_storage_failed");
        }
    }

    public Path pathFor(String storageKey) {
        return resolve(storageKey);
    }

    /** Move an image out of its live path before deleting its DB row. The original name is recoverable on rollback. */
    public String quarantineForDelete(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) return null;
        Path source = resolve(storageKey);
        if (!Files.exists(source)) return null;
        String quarantineName = ".delete-" + storageKey + ".tmp";
        Path quarantine = root.resolve(quarantineName).normalize();
        if (!quarantine.startsWith(root) || !isDeleteTempName(quarantineName)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "not_found");
        }
        try {
            try {
                Files.move(source, quarantine, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(source, quarantine);
            }
            return quarantineName;
        } catch (IOException exception) {
            log.error("Could not stage stored photo deletion {}", storageKey, exception);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "photo_storage_failed");
        }
    }

    public void finalizeQuarantinedDelete(String quarantineName) {
        if (!isDeleteTempName(quarantineName)) return;
        try {
            Files.deleteIfExists(root.resolve(quarantineName).normalize());
        } catch (IOException exception) {
            // Startup cleanup removes committed deletion remnants after checking the DB references.
            log.warn("Could not finish quarantined photo deletion {}", quarantineName, exception);
        }
    }

    public void restoreQuarantinedDelete(String storageKey, String quarantineName) {
        if (!isDeleteTempName(quarantineName)) return;
        try {
            Path quarantine = root.resolve(quarantineName).normalize();
            Path original = resolve(storageKey);
            if (!quarantine.startsWith(root) || !Files.exists(quarantine)) return;
            if (Files.exists(original)) {
                Files.deleteIfExists(quarantine);
            } else {
                try {
                    Files.move(quarantine, original, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(quarantine, original);
                }
            }
        } catch (IOException | RuntimeException exception) {
            log.error("Could not restore photo after a rolled-back deletion {}", storageKey, exception);
        }
    }

    public void deleteQuietly(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) return;
        try {
            Path target;
            if (isGeneratedImageName(storageKey)) {
                target = resolve(storageKey);
            } else if (storageKey.matches("\\.upload-[A-Za-z0-9-]+\\.tmp")) {
                target = root.resolve(storageKey).normalize();
                if (!target.startsWith(root)) return;
            } else {
                return;
            }
            Files.deleteIfExists(target);
        } catch (IOException | RuntimeException exception) {
            log.warn("Could not clean stored photo {}", storageKey, exception);
        }
    }

    public void cleanupOrphans(Collection<String> referencedKeys) {
        Set<String> referenced = new HashSet<>(referencedKeys);
        try (Stream<Path> files = Files.list(root)) {
            files.forEach(path -> {
                String key = path.getFileName().toString();
                if (isDeleteTempName(key)) {
                    String originalKey = key.substring(".delete-".length(), key.length() - ".tmp".length());
                    try {
                        if (referenced.contains(originalKey)) {
                            Path original = resolve(originalKey);
                            if (!Files.exists(original)) Files.move(path, original);
                            else Files.deleteIfExists(path);
                        } else {
                            Files.deleteIfExists(path);
                        }
                    } catch (IOException | RuntimeException exception) {
                        log.warn("Could not recover quarantined photo {}", key, exception);
                    }
                } else if (key.startsWith(".upload-") || (isGeneratedImageName(key) && !referenced.contains(key))) {
                    try { Files.deleteIfExists(path); }
                    catch (IOException exception) { log.warn("Could not clean orphan photo {}", key, exception); }
                }
            });
        } catch (IOException exception) {
            log.warn("Could not scan photo storage for orphan files", exception);
        }
    }

    private Path resolve(String storageKey) {
        if (!isGeneratedImageName(storageKey)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "not_found");
        }
        Path resolved = root.resolve(storageKey).normalize();
        if (!resolved.startsWith(root)) throw new ApiException(HttpStatus.NOT_FOUND, "not_found");
        return resolved;
    }

    private static boolean isDeleteTempName(String value) {
        if (value == null || !value.startsWith(".delete-") || !value.endsWith(".tmp")) {
            return false;
        }
        String originalName = value.substring(".delete-".length(), value.length() - ".tmp".length());
        return isGeneratedImageName(originalName);
    }

    private static boolean isGeneratedImageName(String value) {
        return value != null && value.matches("[0-9a-fA-F-]{36}\\.(jpg|png|webp)");
    }

    private static DetectedImage detectAndValidate(byte[] bytes) {
        if (isPng(bytes)) {
            validateDecodedImage(bytes);
            return new DetectedImage("image/png", ".png");
        }
        if (isJpeg(bytes)) {
            validateDecodedImage(bytes);
            return new DetectedImage("image/jpeg", ".jpg");
        }
        if (isWebp(bytes)) {
            validateWebpContainer(bytes);
            validateDecodedImage(bytes);
            return new DetectedImage("image/webp", ".webp");
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "photo_invalid_format", java.util.Map.of("file", "photo_invalid_format"));
    }

    private static void validateDecodedImage(byte[] bytes) {
        try (ByteArrayInputStream input = new ByteArrayInputStream(bytes);
             ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
            if (imageInput == null) throw invalidImageContent();
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) throw invalidImageContent();
            ImageReader reader = readers.next();
            try {
                reader.setInput(imageInput, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                validateDimensions(width, height);
                // Decode once after dimensions have been bounded, rejecting truncated and malformed image data.
                if (reader.read(0) == null) throw invalidImageContent();
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException exception) {
            throw invalidImageContent();
        }
    }

    private static ApiException invalidImageContent() {
        return new ApiException(HttpStatus.BAD_REQUEST, "photo_invalid_content", java.util.Map.of("file", "photo_invalid_content"));
    }

    private static boolean isPng(byte[] bytes) {
        byte[] signature = new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
        if (bytes.length < signature.length) return false;
        for (int i = 0; i < signature.length; i++) if (bytes[i] != signature[i]) return false;
        return true;
    }

    private static boolean isJpeg(byte[] bytes) {
        return bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8
                && (bytes[2] & 0xff) == 0xff;
    }

    private static boolean isWebp(byte[] bytes) {
        return bytes.length >= 20 && ascii(bytes, 0).equals("RIFF") && ascii(bytes, 8).equals("WEBP");
    }

    private static void validateWebpContainer(byte[] bytes) {
        long riffSize = Integer.toUnsignedLong(ByteBuffer.wrap(bytes, 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt());
        if (riffSize + 8 != bytes.length) throw invalidImageContent();

        int offset = 12;
        boolean extended = false;
        boolean validImageChunk = false;
        while (offset + 8 <= bytes.length) {
            String chunk = ascii(bytes, offset);
            long chunkSize = Integer.toUnsignedLong(ByteBuffer.wrap(bytes, offset + 4, 4)
                    .order(ByteOrder.LITTLE_ENDIAN).getInt());
            int dataOffset = offset + 8;
            if (chunkSize > bytes.length - dataOffset) throw invalidImageContent();
            int length = (int) chunkSize;
            switch (chunk) {
                case "VP8X" -> {
                    if (offset != 12 || length < 10 || bytes[dataOffset + 1] != 0
                            || bytes[dataOffset + 2] != 0 || bytes[dataOffset + 3] != 0) {
                        throw invalidImageContent();
                    }
                    int width = 1 + unsigned24(bytes, dataOffset + 4);
                    int height = 1 + unsigned24(bytes, dataOffset + 7);
                    validateDimensions(width, height);
                    extended = true;
                }
                case "VP8 " -> {
                    if (length < 10 || (bytes[dataOffset] & 1) != 0
                            || (bytes[dataOffset + 3] & 0xff) != 0x9d
                            || (bytes[dataOffset + 4] & 0xff) != 0x01
                            || (bytes[dataOffset + 5] & 0xff) != 0x2a) {
                        throw invalidImageContent();
                    }
                    int width = (bytes[dataOffset + 6] & 0xff) | ((bytes[dataOffset + 7] & 0x3f) << 8);
                    int height = (bytes[dataOffset + 8] & 0xff) | ((bytes[dataOffset + 9] & 0x3f) << 8);
                    validateDimensions(width, height);
                    validImageChunk = true;
                }
                case "VP8L" -> {
                    if (length < 5 || (bytes[dataOffset] & 0xff) != 0x2f) {
                        throw invalidImageContent();
                    }
                    long bits = Integer.toUnsignedLong(ByteBuffer.wrap(bytes, dataOffset + 1, 4)
                            .order(ByteOrder.LITTLE_ENDIAN).getInt());
                    int width = (int) (bits & 0x3fff) + 1;
                    int height = (int) ((bits >>> 14) & 0x3fff) + 1;
                    int version = (int) ((bits >>> 29) & 0x7);
                    if (version != 0) throw invalidImageContent();
                    validateDimensions(width, height);
                    validImageChunk = true;
                }
                default -> {
                    // Other WebP chunks contain metadata or optional features.
                }
            }
            long next = dataOffset + chunkSize + (chunkSize & 1L);
            if (next > bytes.length) throw invalidImageContent();
            offset = (int) next;
        }
        if (offset != bytes.length || !validImageChunk || (extended && bytes.length <= 30)) {
            throw invalidImageContent();
        }
    }

    private static int unsigned24(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) | ((bytes[offset + 1] & 0xff) << 8) | ((bytes[offset + 2] & 0xff) << 16);
    }

    private static void validateDimensions(int width, int height) {
        if (width < 1 || height < 1 || width > 12000 || height > 12000
                || (long) width * height > 25_000_000L) throw invalidImageContent();
    }

    private static String ascii(byte[] bytes, int offset) {
        return new String(bytes, offset, 4, StandardCharsets.US_ASCII);
    }

    public record StoredPhoto(String storageKey, String contentType, long sizeBytes) { }
    private record DetectedImage(String contentType, String extension) { }
}
