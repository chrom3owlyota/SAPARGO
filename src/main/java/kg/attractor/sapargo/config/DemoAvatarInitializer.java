package kg.attractor.sapargo.config;

import kg.attractor.sapargo.storage.PhotoStorageService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;

@Component
@Profile({"demo", "mentor"})
public class DemoAvatarInitializer implements ApplicationRunner {
    private static final List<String> AVATARS = List.of("admin", "driver1", "driver2", "client1", "client2");
    private final JdbcTemplate jdbc;
    private final PhotoStorageService storage;

    public DemoAvatarInitializer(JdbcTemplate jdbc, PhotoStorageService storage) {
        this.jdbc = jdbc;
        this.storage = storage;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        // Only restore files still referenced by the demo migration. User replacements and deletions stay intact.
        var avatars = jdbc.query("""
                select u.id::text as user_id, u.email, p.storage_key
                from photos p join users u on u.id = p.profile_owner_id
                where p.id = md5('sapargo-demo-avatar-v1:' || u.id::text)::uuid
                  and p.storage_key = p.id::text || '.jpg'
                """, (rs, row) -> new Avatar(rs.getString("user_id"), rs.getString("email"),
                rs.getString("storage_key")));
        for (var avatar : avatars) {
            Path destination = storage.pathFor(avatar.storageKey());
            if (Files.exists(destination)) continue;
            String email = avatar.email().toLowerCase(Locale.ROOT);
            int index = AVATARS.indexOf(email.replace("@demo.test", ""));
            if (!email.endsWith("@demo.test") || index < 0) index = avatar.userId().charAt(0) % AVATARS.size();
            var resource = new ClassPathResource("demo/avatars/" + AVATARS.get(index) + ".jpg");
            Path temporary = Files.createTempFile(destination.getParent(), ".upload-", ".tmp");
            try (var input = resource.getInputStream()) {
                Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
                try {
                    Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temporary, destination);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
    }

    private record Avatar(String userId, String email, String storageKey) { }
}
